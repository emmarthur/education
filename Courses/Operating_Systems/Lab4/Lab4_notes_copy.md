# Lab4 Implementation Notes - Using cmd_parse Files

This document explains how we implemented the psush shell using the cmd_parse.c and cmd_parse.h helper files provided by the instructor.

## Overview

Instead of implementing all parsing and execution logic from scratch in psush.c, we:
1. Used the provided cmd_parse.c and cmd_parse.h files for command parsing
2. Implemented the empty blocks in cmd_parse.c's exec_commands() function
3. Integrated cmd_parse functions into psush.c to reduce code duplication

## Implementation Steps

### Step 1: Makefile Setup for cmd_parse Integration

**What we did:**
Updated the Makefile to compile both `psush.c` and `cmd_parse.c` and link them together.

**Why:**
Since `psush.c` uses functions from `cmd_parse.c` (like `parse_commands()` and `exec_commands()`), both files need to be compiled and linked together.

**Implementation:**
- Added `cmd_parse.o` target to compile `cmd_parse.c`
- Updated `psush` target to link both `psush.o` and `cmd_parse.o`
- Added `cmd_parse.h` as a dependency for `psush.o` since `psush.c` includes it

**Reference:** Lines 25-30 in `lab4_instructions.txt` (Makefile requirements)

**The Makefile now:**
- Compiles `psush.c` → `psush.o`
- Compiles `cmd_parse.c` → `cmd_parse.o`
- Links both object files → `psush` executable

### Step 2: Understanding cmd_parse Structure and Setting Up Includes

**What we did:**
Included `cmd_parse.h` in `psush.c` (through `psush.h`) to access the parsing functions and data structures.

**Why:**
The `cmd_parse.h` header file provides:
- Data structures: `cmd_t`, `param_t`, `cmd_list_t` for representing parsed commands
- Constants: `CD_CMD`, `CWD_CMD`, `ECHO_CMD`, `HISTORY_CMD`, `BYE_CMD`, `MAX_STR_LEN`
- Function prototypes: `parse_commands()`, `exec_commands()`, `free_list()`, etc.

**Implementation:**
- Created `psush.h` that includes `cmd_parse.h`
- `psush.c` includes `psush.h`, giving access to all `cmd_parse` definitions

**Reference in lab4_instructions.txt:**
- Lines 138-146: "In my Lab4 directory, there are some source files that you might find helpful: cmd_parse.c, cmd_parse.h, and psush_example.c. They will chop up the command you issue within your program into a nice convenient linked list."

**The key insight:**
Instead of parsing commands manually in `psush.c`, we use `parse_commands()` from `cmd_parse.c` to convert the command line string into a linked list of `cmd_t` structures, each containing the command name, parameters, and redirection information.

**Note on Constants Usage:**
- In `psush.c`: We only use `BYE_CMD` and `HISTORY_CMD` constants
  - `BYE_CMD`: To check if we should exit before calling `exec_commands()`
  - `HISTORY_CMD`: To check if we should NOT add the command to history (since history command shouldn't be in history)
- In `cmd_parse.c`: We use ALL constants (`CD_CMD`, `CWD_CMD`, `ECHO_CMD`, `HISTORY_CMD`) in `exec_commands()` to identify which built-in command to execute
- This separation is correct: `psush.c` handles shell flow/logic, while `cmd_parse.c` handles command execution

### Step 3: Implementing Memory Management Functions in cmd_parse.c

**What we did:**
Implemented the `free_list()` and `free_cmd()` functions in `cmd_parse.c`. These functions were originally just placeholder comments saying "Proof left to the student."

**Why:**
The instructions explicitly state (lines 143-144): "One thing the code does not do is deallocate the memory for the linked lists. That is a task left to the user." Without these implementations, we would have memory leaks because `parse_commands()` allocates memory for the linked list structures.

**Implementation:**
- `free_list()`: Iterates through all commands in the `cmd_list_t`, calls `free_cmd()` for each command, then frees the list structure itself.
- `free_cmd()`: Frees the command string, all parameters in the parameter list, input/output filenames, and finally the `cmd_t` structure itself.

**Reference in lab4_instructions.txt:**
- Lines 143-144: "One thing the code does not do is deallocate the memory for the linked lists. That is a task left to the user."

**The key insight:**
Every time `parse_commands()` is called, it allocates memory for the linked list structures. We must free this memory after execution to prevent memory leaks. These functions handle that cleanup properly.

### Step 4: Setting Up Global Variables for cmd_parse Integration

**What we did:**
Made the `history` array and `current_child_pid` global (non-static) so that `cmd_parse.c` can access them.

**Why:**
The `exec_commands()` function in `cmd_parse.c` needs access to:
- `history` and `history_count` to display command history
- `current_child_pid` for signal handling (SIGINT forwarding to child processes)

**Implementation:**
- Changed from `static` to global in `psush.c` for these variables
- Declared them as `extern` in `psush.h` so `cmd_parse.c` can access them
- Added `extern` declarations in `cmd_parse.c` to use them

**Reference in lab4_instructions.txt:**
- Lines 91-96: Control-C handling requirements (need `current_child_pid`)
- Lines 65-68: History command requirements (need `history` array)

**The key insight:**
Since `exec_commands()` is in `cmd_parse.c` but needs access to shell-specific data (history, signal handling), we share these through global variables. This allows `cmd_parse.c` to handle execution while `psush.c` manages the shell state.

**Note on Code Cleanup:**
After implementing `exec_commands()` in `cmd_parse.c`, we removed the unused functions from `psush.c`:
- `execute_cd()`, `execute_cwd()`, `execute_echo()`, `execute_history()` - These were replaced by implementations in `exec_commands()`
- This reduced `psush.c` from 390 lines to 260 lines (130 lines removed)
- All functionality is now handled by `exec_commands()` in `cmd_parse.c`

### Step 5: Implementing the `cd` Command in `exec_commands()`

**What we did:**
Implemented the `cd` command handling in `exec_commands()` in `cmd_parse.c`. This was originally an empty block with comments asking about the HOME directory.

**Why:**
The instructions require the `cd` command to work in two forms:
1. `cd` (no arguments) → changes to home directory
2. `cd <dir>` → changes to specified directory

**Implementation:**
- Check if `cmd->param_count == 0` (no arguments)
  - If yes: Use `getenv("HOME")` to get the home directory and `chdir()` to it
  - If no: Use `cmd->param_list->param` as the directory and `chdir()` to it
- Handle errors: Return early if `chdir()` fails

**Reference in lab4_instructions.txt:**
- Lines 46-50: "The cd built-in has two forms. One form identifies a target directory, and the other does not. If no target directory is given, it changes to the user's home directory, similar to other shells."

**The key insight:**
`exec_commands()` receives a parsed `cmd_t` structure where `param_list` contains the arguments. For `cd` with no arguments, `param_count` is 0, so we use the HOME environment variable.

### Step 6: Implementing the `cwd` Command in `exec_commands()`

**What we did:**
Implemented the `cwd` command handling in `exec_commands()` in `cmd_parse.c`. The original code had a basic implementation using `getcwd()`, but we kept it and ensured it matches the required output format.

**Why:**
The instructions require the `cwd` command to print the current working directory in the format: `cwd: <directory>`

**Implementation:**
- Use `getcwd()` to get the current working directory
- Print it in the format: `" cwd: %s\n"` (note the space before "cwd" to match the original format)

**Reference in lab4_instructions.txt:**
- Lines 51-55: "The cwd built-in command will display the current working directory. The output format is: `cwd: <directory>`"

**The key insight:**
The `cwd` command was already partially implemented in the original `cmd_parse.c`, but we kept it as-is since it already worked correctly. The `exec_commands()` function handles it by checking if `cmd->cmd` equals `CWD_CMD` and then executing the directory printing logic.

### Step 7: Implementing the `echo` Command in `exec_commands()`

**What we did:**
Implemented the `echo` command handling in `exec_commands()` in `cmd_parse.c`. This was originally an empty block with comments saying "insert code here".

**Why:**
The instructions require the `echo` command to print its arguments separated by spaces, followed by a newline.

**Implementation:**
- Iterate through `cmd->param_list` (the linked list of parameters)
- Print each parameter with a space between them (except before the first one)
- Print a newline at the end
- Use a `first` flag to determine when to print spaces

**Reference in lab4_instructions.txt:**
- Lines 56-60: "The echo built-in command will display its arguments on stdout, each separated by a single space, followed by a newline character."

**The key insight:**
The `cmd_t` structure's `param_list` is a linked list of `param_t` structures. We iterate through this list to print all arguments. The `parse_commands()` function in `cmd_parse.c` already handles parsing the arguments and building this linked list, so we just need to traverse it and print.

### Step 8: Implementing the `history` Command in `exec_commands()`

**What we did:**
Implemented the `history` command handling in `exec_commands()` in `cmd_parse.c`. This was originally an empty block with a comment saying "display the history here".

**Why:**
The instructions require the `history` command to display the last 15 commands, numbered starting from 1.

**Implementation:**
- Created a helper function `execute_history_display()` in `cmd_parse.c`
- This function iterates through the `history` array (which is shared via global variable)
- Prints each history entry in the format: `"<number>: <command>\n"`
- The history array is managed in `psush.c` via `add_to_history()` function

**Reference in lab4_instructions.txt:**
- Lines 65-68: "The history built-in command will display the last 15 commands that were successfully executed, numbered starting from 1."

**The key insight:**
The history is stored in `psush.c` as a global array, but `exec_commands()` in `cmd_parse.c` needs to display it. We access it through the global variable we set up in Step 4. The `execute_history_display()` helper function provides a clean interface for this.

### Step 9: Implementing External Command Execution in `exec_commands()`

**What we did:**
Implemented external command execution in `exec_commands()` in `cmd_parse.c`. This was originally an empty block with comments about creating and executing a single command.

**Why:**
The instructions require executing external commands (like `ls`, `cat`, `grep`, etc.) using `fork()` and `execvp()`. These are commands that are not built-in to the shell.

**Implementation:**
- Build an `argv` array from `cmd_t` structure using `build_argv_from_cmd()` helper function
- Fork a child process
- In the child: Handle I/O redirection (if `<` or `>` are present), then call `execvp()`
- In the parent: Set `current_child_pid` for signal handling, wait for child, check if killed by SIGINT

**Reference in lab4_instructions.txt:**
- Lines 70-86: External command execution requirements
- Lines 112-122: Redirection requirements (`<` for stdin, `>` for stdout)

**The key insight:**
External commands need to run in a separate process. We use `fork()` to create a child process, then `execvp()` to replace the child's code with the external program. The `cmd_t` structure already has `input_file_name` and `output_file_name` fields populated by `parse_commands()`, so we just need to open those files and redirect stdin/stdout using `dup2()`. The `execvp()` call is at line 295 for single commands and line 381 for pipeline commands.


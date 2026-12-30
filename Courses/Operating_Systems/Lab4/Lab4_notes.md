# Lab 4 Progress Notes

## Step 1: Makefile Variables for Compiler Flags ✓

### Instruction Reference
Lines 22-23 of lab4_instructions.txt:
> "You must use the following gcc command line options in your Makefile when compiling your code (make your life easier, use variables). -g -Wall -Wshadow -Wunreachable-code -Wredundant-decls -Wmissing-declarations -Wold-style-definition -Wmissing-prototypes -Wdeclaration-after-statement -Wno-return-local-addr -Wuninitialized -Wextra -Wunused -Werror"

### Concept Explanation
Using variables in the Makefile:
- **Centralizes compiler flags** - All flags are in one place, making them easy to update
- **Makes updates easier** - Change once, applies everywhere
- **Reduces errors** - Less chance of typos when flags are reused

### Implementation
```makefile
CC = gcc
CFLAGS = -g -Wall -Wshadow -Wunreachable-code -Wredundant-decls -Wmissing-declarations -Wold-style-definition -Wmissing-prototypes -Wdeclaration-after-statement -Wno-return-local-addr -Wuninitialized -Wextra -Wunused -Werror
```

- `CC = gcc` defines the compiler to use
- `CFLAGS` contains all the required compiler flags that will be used for all compilation

### Status: ✓ Verified and Fixed
- All required flags are present
- Fixed line continuation issue (CFLAGS must be on one line or use backslash continuation)

---

## Step 2: Add the `all` Target ✓

### Instruction Reference
Line 25 of lab4_instructions.txt:
> "• all – should build all out-of-date programs and prerequisites."

### Concept Explanation
The `all` target is the default target when you run `make` (or `make all`). It should build everything needed for the project. By making it depend on `psush`, running `make` will automatically build the psush program and all its dependencies.

### Implementation
```makefile
all: psush
```

This creates a dependency: when you build `all`, it will first ensure `psush` is built (and recursively, all of `psush`'s dependencies).

### Status: ✓ Verified
- `all` target correctly depends on `psush`

---

## Step 3: Add the `clean` Target ✓

### Instruction Reference
Line 26 of lab4_instructions.txt:
> "• clean – clean up the compiled files and editor chaff."

### Concept Explanation
The `clean` target removes all compiled files (object files `.o` and executables) and editor backup files. This allows you to start with a fresh build, which is useful for:
- Testing that your Makefile correctly rebuilds everything
- Removing temporary files before submission
- Ensuring no leftover files interfere with compilation

### Implementation
```makefile
clean:
	rm -f psush psush.o *.o *~
```

- `rm -f` removes files without erroring if they don't exist
- `psush` is the executable to remove
- `psush.o` is the object file
- `*.o` removes all object files (useful if you have multiple source files)
- `*~` removes editor backup files (like `file~`)

**Important:** The command line after `clean:` must start with a **tab**, not spaces!

### Status: ✓ Verified
- `clean` target correctly removes executable, object files, and editor backups
- Proper tab indentation used

---

## Step 4: Add the `psush.o` Target ✓

### Instruction Reference
Line 28 of lab4_instructions.txt:
> "• psush.o – build the psush.c file, if necessary"

### Concept Explanation
The `psush.o` target compiles the source file `psush.c` into an object file `psush.o`. Make will only rebuild this if:
- `psush.c` has been modified since `psush.o` was created, OR
- `psush.o` doesn't exist

This incremental compilation saves time - you don't recompile unchanged files. The `-c` flag tells gcc to compile but not link (create object file only, don't create an executable yet).

### Implementation
```makefile
psush.o: psush.c
	$(CC) $(CFLAGS) -c psush.c -o psush.o
```

- `psush.o: psush.c` declares that `psush.o` depends on `psush.c`
- `$(CC)` expands to `gcc` (the compiler variable)
- `$(CFLAGS)` expands to all the compiler flags we defined
- `-c` tells gcc to compile only (create object file, don't link)
- `-o psush.o` specifies the output filename

**Important:** The command line must start with a **tab**, not spaces!

### Status: ✓ Verified
- `psush.o` target correctly depends on `psush.c`
- Uses variables `$(CC)` and `$(CFLAGS)` properly
- Includes `-c` flag for compilation only
- Proper tab indentation used

---

## Step 5: Add the `psush` Target (Linking) ✓

### Instruction Reference
Line 27 of lab4_instructions.txt:
> "• psush – linking the program, rebuilding the psush.o file, if necessary"

### Concept Explanation
The `psush` target links the object file(s) into the final executable program. This is the final step in the build process:
1. First, `psush.c` is compiled into `psush.o` (object file)
2. Then, `psush.o` is linked into `psush` (executable)

By making `psush` depend on `psush.o`, Make will automatically:
- Check if `psush.o` exists and is up-to-date
- Rebuild `psush.o` if `psush.c` changed
- Then link `psush.o` into the `psush` executable

This creates the complete dependency chain: `all` → `psush` → `psush.o` → `psush.c`

### Implementation
```makefile
psush: psush.o
	$(CC) $(CFLAGS) psush.o -o psush
```

- `psush: psush.o` declares that `psush` depends on `psush.o`
- `$(CC) $(CFLAGS)` uses the compiler and all flags
- `psush.o` is the input object file to link
- `-o psush` specifies the output executable name

**Important:** The command line must start with a **tab**, not spaces!

### Status: ✓ Verified
- `psush` target correctly depends on `psush.o`
- Uses variables `$(CC)` and `$(CFLAGS)` properly
- Links object file into executable
- Proper tab indentation used
- Complete dependency chain: `all` → `psush` → `psush.o` → `psush.c`

---

## Step 6: Create Minimal `psush.c` File ✓

### Instruction Reference
Lines 32-35 of lab4_instructions.txt:
> "You will be creating your own UNIX shell. You've heard about bash, csh, sh, tcsh, zsh, and others. Now you will write psush. It will not be as capable as the other shells, but it will be yours to improve."

### Concept Explanation
Before we can test our Makefile, we need a minimal C source file that will compile. This gives us:
- A starting point to build from
- A way to verify the Makefile works correctly
- A foundation to add functionality incrementally

Starting with the absolute minimum (just a main function that returns) allows us to test compilation before adding complexity.

### Implementation
```c
#include <stdio.h>

int main(void)
{
    return 0;
}
```

- `#include <stdio.h>` provides standard I/O functions (we'll need this later)
- `int main(void)` is the entry point of the program
- `return 0;` indicates successful program termination

### Status: ✓ Verified
- Basic C program structure is correct
- Will compile successfully with our Makefile
- Ready for incremental feature addition

---

## Step 7: Add Necessary Header Includes ✓

### Instruction Reference
Lines 70-83 of lab4_instructions.txt (prompt requirements) and throughout the instructions for various features:
- Prompt needs: getcwd(), getenv(), gethostname(), isatty()
- Built-in commands need: chdir(), getcwd()
- External commands need: fork(), exec() family
- Signal handling needs: signal(), SIGINT
- Memory management needs: malloc(), free()

### Concept Explanation
We need to include the standard C library headers that provide the functions we'll use throughout the shell:
- `<stdio.h>` - Standard I/O (printf, fprintf, etc.)
- `<stdlib.h>` - Standard library (malloc, free, getenv, exit, etc.)
- `<string.h>` - String operations (strcpy, strcmp, strlen, etc.)
- `<unistd.h>` - POSIX functions (fork, exec, getcwd, chdir, gethostname, isatty, etc.)
- `<signal.h>` - Signal handling (signal, SIGINT, etc.)

Adding these now ensures we have all the necessary function declarations available as we build the shell.

### Implementation
```c
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>
#include <signal.h>
```

### Status: ✓ Verified
- All necessary header files included
- Ready for implementing shell functionality

---

## Step 8: Create Function to Get Current Working Directory ✓

### Instruction Reference
Lines 70-83 of lab4_instructions.txt:
> "The prompt presented to the user of your shell must look like the following: PSUsh current-working-directory user-name@system-name # where "current-working-directory" is the name of the directory the process is current "in." Every process has a current working directory. For the current working directory, the getcwd() function should help"

### Concept Explanation
We need to get the current working directory to display it in the prompt. The `getcwd()` function retrieves this. By wrapping it in a helper function:
- We isolate this functionality for reuse
- We can handle errors consistently later
- We make the code more modular and testable

The `getcwd(NULL, 0)` call with NULL and 0 tells the function to automatically allocate a buffer of the right size. This is a GNU extension that makes it easier to use - we don't have to guess the buffer size.

### Implementation
```c
char *get_current_dir(void)
{
    char *cwd = NULL;
    
    cwd = getcwd(NULL, 0);
    return cwd;
}
```

- `getcwd(NULL, 0)` allocates a buffer and returns the current directory path
- Returns `NULL` on error (we'll handle errors later)
- **Important:** The caller must free the returned string to avoid memory leaks!

### Question & Answer
**Q: Why do we have the size variable in there? It seems redundant.**

**A:** You're absolutely right! The `size_t size = 0;` variable is completely redundant. When you call `getcwd(NULL, 0)`, the function automatically allocates a buffer of the correct size for you. The `NULL` tells it to allocate memory, and `0` tells it to figure out the size itself. So we don't need (and shouldn't have) a `size` variable at all. The function was corrected to remove this redundancy.

### Status: ✓ Verified and Fixed
- Function correctly uses `getcwd(NULL, 0)` for automatic buffer allocation
- Removed redundant `size` variable (not needed with NULL/0 approach)
- Function is ready to be used for prompt display

---

## Step 9: Create Function to Get Username ✓

### Instruction Reference
Lines 70-83 of lab4_instructions.txt:
> "where "user-name" is the Linux account name of the person running your psush... Consider looking in the environment variables for something that contains that log name of the current user."

### Concept Explanation
We need the username to display in the prompt. The username is stored in the `USER` environment variable. By using `getenv("USER")`, we can retrieve it. Wrapping this in a helper function:
- Keeps the code consistent with other helper functions
- Makes it easy to change the source later if needed
- Provides a clean interface for getting the username

**Important:** `getenv()` returns a pointer to the environment variable's value - we don't need to (and shouldn't) free this memory. It's managed by the system.

### Implementation
```c
char *get_username(void)
{
    return getenv("USER");
}
```

- `getenv("USER")` retrieves the username from environment variables
- Returns `NULL` if `USER` is not set (we'll handle that later)
- No memory management needed - the pointer is to system-managed memory

### Status: ✓ Verified
- Function correctly uses `getenv("USER")` to retrieve username
- Simple and clean implementation
- Ready to be used for prompt display

---

## Step 10: Create Function to Get Hostname ✓

### Instruction Reference
Lines 70-83 of lab4_instructions.txt:
> "The "system-name" is the fully qualified domain name of the system on which the psush is running... For the fully qualified domain name of the system, consider something like gethostname()."

### Concept Explanation
We need the hostname (system name) to display in the prompt. The `gethostname()` function retrieves this. Unlike `getenv()`, `gethostname()` requires us to provide a buffer. We:
- Allocate a buffer (256 bytes is typically sufficient)
- Call `gethostname()` to fill the buffer
- Handle errors (allocation failure or gethostname failure)
- Return the allocated string (caller must free it)

This function allocates memory, so the caller is responsible for freeing it to avoid memory leaks.

### Implementation
```c
char *get_hostname(void)
{
    char *hostname = NULL;
    size_t size = 256;
    
    hostname = malloc(size);
    if (hostname == NULL) {
        return NULL;
    }
    
    if (gethostname(hostname, size) != 0) {
        free(hostname);
        return NULL;
    }
    
    return hostname;
}
```

- Allocates a 256-byte buffer for the hostname
- Checks for malloc failure and returns NULL if allocation fails
- Calls `gethostname()` to fill the buffer
- If `gethostname()` fails (returns non-zero), frees the buffer and returns NULL
- Returns the hostname string on success
- **Important:** The caller must free the returned string to avoid memory leaks!

### Status: ✓ Verified
- Function correctly allocates buffer and calls `gethostname()`
- Proper error handling for both malloc and gethostname failures
- Memory is properly managed (freed on error)
- Ready to be used for prompt display

---

## Step 11: Create Function to Display the Prompt ✓

### Instruction Reference
Lines 70-86 of lab4_instructions.txt:
> "The prompt presented to the user of your shell must look like the following: PSUsh current-working-directory user-name@system-name # ... In addition, you should only show the prompt if stdout is connected to a terminal device (a tty device). You might consider the isatty() function. If stdout is not connected to a terminal, no prompt should be displayed (not a tty device)."

### Concept Explanation
The prompt function is the user interface of our shell. It:
1. **Checks if stdout is a terminal** - Using `isatty(STDOUT_FILENO)` to detect if output is redirected to a file. If not a terminal, we skip displaying the prompt (as required).
2. **Gathers information** - Gets current directory, username, and hostname using our helper functions.
3. **Handles errors gracefully** - If any value is NULL, uses "?" as a fallback.
4. **Displays the prompt** - Formats and prints in the exact format required: "PSUsh current-working-directory\nuser-name@system-name # "
5. **Manages memory** - Frees any allocated memory (cwd and hostname) after use. Username doesn't need freeing since it's from getenv().

The `fflush(stdout)` ensures the prompt is displayed immediately, which is important for interactive shells.

### Implementation
```c
void display_prompt(void)
{
    char *cwd = NULL;
    char *username = NULL;
    char *hostname = NULL;
    
    if (!isatty(STDOUT_FILENO)) {
        return;
    }
    
    cwd = get_current_dir();
    username = get_username();
    hostname = get_hostname();
    
    if (cwd == NULL) {
        cwd = "?";
    }
    if (username == NULL) {
        username = "?";
    }
    if (hostname == NULL) {
        hostname = "?";
    }
    
    printf("PSUsh %s\n%s@%s # ", cwd, username, hostname);
    fflush(stdout);
    
    if (cwd != NULL && strcmp(cwd, "?") != 0) {
        free(cwd);
    }
    if (hostname != NULL && strcmp(hostname, "?") != 0) {
        free(hostname);
    }
}
```

- `isatty(STDOUT_FILENO)` checks if stdout is a terminal - returns early if not
- Gets cwd, username, hostname using helper functions
- Uses "?" as fallback if any value is NULL
- Prints prompt in required format: "PSUsh current-working-directory\nuser-name@system-name # "
- `fflush(stdout)` ensures immediate display
- Frees allocated memory (cwd and hostname) - only frees if they're not NULL and not "?"
- Username doesn't need freeing (it's from getenv(), system-managed)

### Status: ✓ Verified
- Function correctly checks for tty before displaying
- Properly gets and displays all prompt components
- Handles NULL values gracefully with "?" fallback
- Memory is properly managed (frees malloc'd strings)
- Prompt format matches requirements exactly
- Ready to be called from main loop

---

## Step 12: Add Function Prototypes and Test Prompt ✓

### Instruction Reference
Line 23 of lab4_instructions.txt (compiler flags):
> "-Wmissing-prototypes" - This flag requires function prototypes to be declared before functions are defined.

### Concept Explanation
The compiler flag `-Wmissing-prototypes` (part of our required CFLAGS) requires that all functions have their prototypes declared before they're used. This is a good practice because:
- It helps catch type mismatches early
- It allows the compiler to check function calls against declarations
- It's required by our strict compiler flags

We need to add function prototypes (declarations) before the function definitions.

### Implementation
```c
/* Function prototypes */
char *get_current_dir(void);
char *get_username(void);
char *get_hostname(void);
void display_prompt(void);
```

These declarations go after the `#include` statements and before the function definitions.

### Question & Answer
**Q: Can I use "empty" instead of "?" as a fallback?**

**A:** Yes, you can use an empty string `""` instead of `"?"` as a fallback. Both work fine. The "?" is slightly more informative for debugging (you can see that a value failed to retrieve), but an empty string is also acceptable. The user chose to keep "?" which is perfectly fine.

### Status: ✓ Verified
- Function prototypes added correctly
- Code compiles without errors or warnings
- Prompt function tested and working
- Ready to add main loop for reading commands

---

## Step 13: Create Main Loop Structure ✓

### Instruction Reference
Lines 32-35 of lab4_instructions.txt:
> "You will be creating your own UNIX shell... Your shell, psush (and it must be called that), will process 2 different classes of commands: built-in commands and external commands."

### Concept Explanation
A shell needs a main loop that continuously:
1. **Displays the prompt** - Shows the user where they are and that the shell is ready
2. **Reads a command line** - Gets input from the user
3. **Processes the command** - Executes built-in or external commands
4. **Repeats** - Goes back to step 1 until the user exits

The loop continues until:
- User types "bye" command (we'll implement this)
- User presses Ctrl-D (EOF) - `fgets()` returns NULL
- An error occurs

We use `fgets()` to read input because it's safe (prevents buffer overflow) and handles EOF (Ctrl-D) correctly.

### Implementation
```c
int main(void)
{
    char line[1024];
    
    while (1) {
        display_prompt();
        
        if (fgets(line, sizeof(line), stdin) == NULL) {
            break;
        }
        
        /* Remove newline if present */
        if (line[strlen(line) - 1] == '\n') {
            line[strlen(line) - 1] = '\0';
        }
        
        /* TODO: Process command */
    }
    
    return 0;
}
```

- `char line[1024]` - Buffer to hold the command line (1023 chars + null terminator)
- `while (1)` - Infinite loop (we break on EOF)
- `display_prompt()` - Shows the prompt each iteration
- `fgets(line, sizeof(line), stdin)` - Reads a line safely
- If `fgets()` returns NULL, it means EOF (Ctrl-D) or error, so we break
- Remove trailing newline that `fgets()` includes
- TODO comment marks where we'll add command processing

### Status: ✓ Verified
- Main loop structure created
- Program stays running and waits for input
- Handles EOF (Ctrl-D) correctly by breaking the loop
- Ready to add command processing

---

## Step 14: Implement the "bye" Built-in Command ✓

### Instruction Reference
Lines 42-44 of lab4_instructions.txt:
> "bye - The bye built-in command will exit psush. If the user types a Control-D at the command line (as the first character on the line), the result will be the same as the bye built-in command."

### Concept Explanation
The "bye" command is the first built-in command we implement. It allows the user to exit the shell gracefully. We need to:
1. **Check if the command is "bye"** - Compare the input line to "bye"
2. **Handle whitespace** - Skip leading spaces/tabs before checking
3. **Exit the loop** - Break out of the main loop when "bye" is detected
4. **Handle empty lines** - If user just presses Enter, skip processing

Note: Ctrl-D (EOF) is already handled in the main loop - when `fgets()` returns NULL, we break, which has the same effect as "bye".

### Implementation
```c
int is_bye_command(const char *line)
{
    if (line == NULL) {
        return 0;
    }
    
    /* Skip leading whitespace */
    while (*line == ' ' || *line == '\t') {
        line++;
    }
    
    /* Check if it's "bye" */
    if (strcmp(line, "bye") == 0) {
        return 1;
    }
    
    return 0;
}
```

And in `main()`:
```c
/* Remove newline if present */
if (strlen(line) > 0 && line[strlen(line) - 1] == '\n') {
    line[strlen(line) - 1] = '\0';
}

/* Check for empty line */
if (strlen(line) == 0) {
    continue;
}

/* Check for bye command */
if (is_bye_command(line)) {
    break;
}
```

- `is_bye_command()` checks if the line is "bye" (after skipping whitespace)
- Returns 1 if it's "bye", 0 otherwise
- In main loop: skip empty lines, check for "bye" and break if found
- Safe newline removal: check `strlen(line) > 0` before accessing `line[strlen(line) - 1]`

### Status: ✓ Verified
- Function prototype added correctly
- `is_bye_command()` function implemented
- Handles leading whitespace correctly
- Empty lines are skipped
- "bye" command exits the shell
- Ctrl-D (EOF) already handled in main loop (same effect as "bye")
- Code compiles without errors or warnings

---

## Note on Questions
Any questions about understanding steps or parts of the assignment will be documented in this file for future reference.

---

## Understanding `char *` Types and Arrays of Pointers

### Question: Difference between array of pointers to chars vs array of pointers to strings

**Answer:** There is NO difference! A string IS an array of characters (or a pointer to characters). So "array of pointers to chars" and "array of pointers to strings" mean the same thing.

### The Confusion with `char *` Type

**The Problem:** `char *` is ambiguous and can mean different things depending on context:

1. **A single string:**
   ```c
   char *str = "hello";  // str is a pointer to a string
   ```

2. **An array of strings (array of char* pointers):**
   ```c
   char *history[15];  // Array of 15 pointers, each pointing to a string
   ```

3. **NOT an array of individual characters:**
   ```c
   char arr[100];  // This is an array of 100 characters (not char*)
   ```

### Key Distinctions:

- `char *str` = a pointer to a string (one string)
- `char *arr[10]` = an array of 10 pointers, each pointing to a string (10 strings)
- `char arr[10]` = an array of 10 characters (not pointers, actual characters)

### Array Indexing with Pointers

When you have `char *history[MAX_HISTORY]`:
- `history[0]` and `history[1]` are separated by `sizeof(char *)` bytes (typically 8 bytes on 64-bit systems)
- The array stores **pointers**, so indexing moves by the size of a pointer, NOT by the size of what the pointer points to
- The actual strings are stored separately in memory (via malloc)
- `memmove(&history[0], &history[1], ...)` moves the pointers themselves, not the strings

### Why This is Confusing:

If someone says "I have a data structure of type `char *`", you can't tell if they mean:
- A single string (`char *str`)
- An array of strings (`char *arr[10]`)
- A pointer to a character array (`char *ptr`)

**You need context to understand!** The declaration syntax tells you:
- `char *name` = one pointer (one string)
- `char *name[10]` = array of 10 pointers (10 strings)
- `char name[10]` = array of 10 characters (not pointers)

This is a common source of confusion in C programming!

---

## Understanding `strtok_r()` Function

### Question: Explain the token assignment line `token = strtok_r(line_copy, " \t", &saveptr);`

**Answer:** `strtok_r()` is a function that splits a string into tokens (pieces) based on delimiters.

### Breaking it down:

**The line:**
```c
token = strtok_r(line_copy, " \t", &saveptr);
```

**Parameters:**
1. **`line_copy`** - The string to split (first call uses the original string)
2. **`" \t"`** - Delimiters (space and tab). The function splits wherever it finds these characters
3. **`&saveptr`** - Pointer to a variable that `strtok_r()` uses to remember where it left off (needed for subsequent calls)

**Return value:**
- Returns a pointer to the first token found, or `NULL` if no more tokens

### How it works:

**First call:**
```c
token = strtok_r(line_copy, " \t", &saveptr);
```
- Looks for the first token (skips leading spaces/tabs)
- Returns pointer to that token
- Saves position in `saveptr` for next call

**Subsequent calls:**
```c
token = strtok_r(NULL, " \t", &saveptr);
```
- Pass `NULL` as first argument (tells it to continue from where it left off)
- Uses `saveptr` to know where to continue
- Returns next token, or `NULL` when done

### Example:

If `line_copy` contains `"ls -l -a"`:

```c
token = strtok_r(line_copy, " \t", &saveptr);
// token now points to "ls"

token = strtok_r(NULL, " \t", &saveptr);
// token now points to "-l"

token = strtok_r(NULL, " \t", &saveptr);
// token now points to "-a"

token = strtok_r(NULL, " \t", &saveptr);
// token is now NULL (no more tokens)
```

### Why `&saveptr`?

The `&` means "address of" - we're passing the address of `saveptr` so `strtok_r()` can modify it to remember the position. This is why it's called `strtok_r` (the `_r` stands for "reentrant" - thread-safe version).

### Why make a copy?

`strtok_r()` modifies the original string by replacing delimiters with `'\0'` (null terminators). Since `line` is `const char *`, we can't modify it, and we don't want to modify the original anyway, so we make a copy.

### Key Points:
- `strtok_r()` splits strings by delimiters (spaces, tabs, etc.)
- First call uses the string, subsequent calls use `NULL`
- The `saveptr` parameter remembers position between calls
- The function modifies the string (replaces delimiters with `'\0'`)
- Always make a copy if you need to preserve the original string

---

## Understanding External Commands (fork/exec)

### Concept: Fork and Exec

External commands (like `ls`, `cat`, `wc`) are programs that exist on the system. To run them from our shell, we need to:

1. **Fork a child process** - Create a copy of our process
2. **In the child**: Execute the external program (replaces the child process)
3. **In the parent**: Wait for the child to finish

### Fork Process

```c
pid_t pid = fork();
```

- `fork()` creates a child process (exact copy of parent)
- Returns:
  - `< 0` = error (fork failed)
  - `= 0` = we're in the child process
  - `> 0` = we're in the parent (value is child's process ID)

### Exec Process

```c
execvp(args[0], args);
```

- `execvp()` replaces the current process with a new program
- `args[0]` = command name (e.g., `"ls"`)
- `args` = array of arguments (like `argv` in main)
- If successful, `execvp()` never returns (process is replaced)
- If it fails, it returns and we can handle the error

### Wait Process

```c
int status;
wait(&status);
```

- `wait()` blocks the parent until the child finishes
- `status` is filled in with child's exit information:
  - Exit code (if exited normally)
  - Signal number (if killed by signal)
- We'll use `status` later for signal handling

### Key Points:
- `fork()` creates a child process
- Child and parent run simultaneously
- `execvp()` replaces child process with new program
- Parent waits for child to finish
- Child's exit status is captured in `status`

---

## Understanding Redirection (stdin/stdout)

### Concept: File Redirection

Redirection allows commands to read from files or write to files instead of the terminal:
- `< file` = read from file (stdin redirection)
- `> file` = write to file (stdout redirection)

### Parsing Redirection

Since `<` and `>` always have spaces around them, they appear as separate tokens:
- `"wc < file.txt"` → `["wc", "<", "file.txt"]`
- `"ls > output.txt"` → `["ls", ">", "output.txt"]`

We need to:
1. Find `<` and `>` tokens in the args array
2. Extract the filename that follows
3. Remove the redirection tokens from args (so `execvp()` doesn't see them)

### Performing Redirection

In the child process, before `execvp()`:

```c
/* Redirect stdin */
if (input_file != NULL) {
    fd = open(input_file, O_RDONLY);
    dup2(fd, STDIN_FILENO);
    close(fd);
}

/* Redirect stdout */
if (output_file != NULL) {
    fd = open(output_file, O_CREAT | O_WRONLY | O_TRUNC, 0644);
    dup2(fd, STDOUT_FILENO);
    close(fd);
}
```

### Explanation:

**`open()` function:**
- Opens a file and returns a file descriptor
- `O_RDONLY` = open for reading (stdin)
- `O_WRONLY | O_CREAT | O_TRUNC` = open for writing, create if doesn't exist, truncate if exists (stdout)
- `0644` = file permissions (rw-r--r--)

**`dup2()` function:**
- Duplicates a file descriptor
- `dup2(fd, STDIN_FILENO)` makes stdin point to the file
- `dup2(fd, STDOUT_FILENO)` makes stdout point to the file
- After `dup2()`, stdin/stdout are redirected to the file

**`close()` function:**
- Closes the file descriptor
- We close `fd` because `dup2()` creates a copy, so we don't need the original

### Key Points:
- Redirection happens in the child process (before `execvp()`)
- `open()` opens the file
- `dup2()` redirects stdin/stdout to the file
- `close()` closes the original file descriptor
- The redirected file descriptors are inherited by `execvp()`

---

## Step 22f: Split command line by pipes - Part 2 (split by `|`)

### Reference
- `lab4_instructions.txt` lines 167-183: Pipeline requirements

### Concept Explanation
After making a copy of the input line, we need to split it by the pipe character `|` to separate individual commands. For example:
- `"ls | wc"` → `["ls ", " wc"]` (note: spaces around the pipe are still present)
- `"cat file.txt | grep hello | wc -l"` → `["cat file.txt ", " grep hello ", " wc -l"]`

We use `strtok_r()` (reentrant version of `strtok`) because it's thread-safe and allows us to save our position in the string. The function modifies the string by replacing delimiters with `\0`, which is why we made a copy first.

### Implementation Verified
✅ The code correctly:
- Uses `strtok_r(line_copy, "|", &saveptr)` to start splitting
- Loops while `token != NULL` and `num_commands < 32` (safety limit)
- Stores each token in the `commands` array
- Increments `num_commands` for each command found
- Checks if we have at least one command before proceeding
- Frees `line_copy` if no commands found

### Next Step
We need to trim leading and trailing whitespace from each command string, since splitting by `|` leaves spaces around the pipe character.

---

## Step 22g: Trim whitespace from commands - Part 1 (helper function)

### Reference
- `lab4_instructions.txt` lines 167-183: Pipeline requirements

### Concept Explanation
After splitting by `|`, each command string may have leading/trailing whitespace (e.g., `" ls "` or `" wc"`). We need a helper function to trim this whitespace before parsing arguments.

### Implementation Verified
✅ The `trim_whitespace()` helper function correctly:
- Finds the first non-whitespace character (skips spaces, tabs, newlines)
- Finds the last non-whitespace character
- Moves the trimmed portion to the beginning of the string
- Null-terminates the result

---

## Step 22h: Trim whitespace from commands - Part 2 (apply to each command)

### Reference
- `lab4_instructions.txt` lines 167-183: Pipeline requirements

### Concept Explanation
After splitting the pipeline into individual commands, we need to trim whitespace from each command string before we can parse their arguments.

### Implementation Verified
✅ The code correctly loops through each command in the `commands` array and calls `trim_whitespace()` on each one.

### Next Step
Now we need to actually execute the pipeline by:
1. Creating pipes to connect the commands
2. Forking processes for each command
3. Setting up input/output redirection for each process
4. Executing each command with `execvp()`

---

## Refactoring: Extract Command Parsing and Execution

### Concept Explanation
To avoid code duplication between `execute_external` and `execute_pipeline`, we created a helper function `parse_and_execute_command()` that:
- Parses a command string into arguments
- Handles `<` and `>` file redirection
- Executes the command with `execvp()`
- Assumes it's already running in a child process (doesn't fork)

This function is now used by both:
- `execute_external()`: forks, then calls the helper in the child
- `execute_pipeline()`: already in a forked child, so calls the helper directly

### Benefits:
- Eliminates code duplication
- Makes the code easier to maintain
- Ensures consistent behavior between single commands and pipeline commands

---

## Step 22i-22o: Complete Pipeline Implementation

### Reference
- `lab4_instructions.txt` lines 167-183: Pipeline requirements

### Implementation Summary:
1. **Declared variables** for pipes, PIDs, and status
2. **Created pipes** to connect commands (N-1 pipes for N commands)
3. **Forked processes** for each command
4. **Set up input redirection** in each child (from previous pipe or original stdin)
5. **Set up output redirection** in each child (to next pipe or original stdout)
6. **Executed commands** using the refactored `parse_and_execute_command()` helper
7. **Waited for all children** in the parent process
8. **Cleaned up pipes** and freed memory

### Key Concepts:
- **Pipes**: Each pipe has two file descriptors - `[0]` for reading, `[1]` for writing
- **Redirection**: First command reads from stdin, last command writes to stdout, middle commands read/write from/to pipes
- **Process Management**: Parent waits for all children to prevent zombies
- **Signal Handling**: Parent checks if any child was killed by SIGINT and prints a message

### Implementation Verified
✅ Pipeline implementation is complete and compiles successfully!


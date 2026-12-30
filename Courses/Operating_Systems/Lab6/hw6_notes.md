# Lab 6 Step-by-Step Notes

This document contains detailed explanations for each step of the assignment, including what to do, why to do it, and the underlying concepts.

---

## Step 1: Create the project directory and basic file structure ✅

### What to do:
1. Navigate to your Lab6 directory (or create it if needed)
2. Create an empty file named `vargon-threads.c`
3. Create an empty file named `vargon.h`
4. Create an empty file named `Makefile`

### Why:
- Establishes the project structure
- Ensures required filenames are in place
- The Makefile will build `vargon-threads.c` into `vargon`

### Concepts:
- **Project organization**: Separating source files, header files, and build configuration files
- **Makefile**: A build automation tool that defines rules for compiling and linking your program

### Status: ✅ COMPLETED

---

## Step 2: Add basic includes and main function skeleton

### What to do:
Open `vargon-threads.c` and add the following includes and basic main function:

```c
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>
#include <pthread.h>
#include <getopt.h>
#include <time.h>
#include <argon2.h>
#include "vargon.h"

int main(int argc, char *argv[]) {
    return 0;
}
```

### Why:
- **Standard library includes**: Provide I/O, memory management, string operations, system calls
- **pthread.h**: Required for multi-threading functionality
- **getopt.h**: For parsing command-line options (-H, -P, -o, -t, -v, -h, -n)
- **time.h**: For timing measurements (thread execution time)
- **argon2.h**: The argon2 library header (from example - needed for argon2_verify function)
- **vargon.h**: Your local header file for shared declarations
- **main()**: Entry point with argc (argument count) and argv (argument vector)

### Concepts:
- **#include directives**: Preprocessor commands that copy the contents of header files into your source
- **Header files**: Contain function declarations, type definitions, and constants
- **main() signature**: Standard C entry point - argc is number of arguments, argv is array of argument strings
- **argon2.h**: External library header - we'll link against the library in the Makefile

### Status: ✅ COMPLETED

---

## Step 3: Add compiler and basic variables to Makefile ✅

### What to do:
Open `Makefile` and add compiler variables and CFLAGS with all required warning flags.

### Why:
- Sets up the compiler and debug flags
- Includes all required warning flags from instructions
- `-Werror` makes warnings into errors (required by assignment)

### Concepts:
- Makefile variables: `VAR = value` syntax
- `$(VAR)`: Variable expansion
- `CFLAGS`: Compiler flags passed to gcc
- Line continuation with `\` for readability

### Status: ✅ COMPLETED

---

## Step 4: Add argon2 library paths to Makefile ✅

### What to do:
Add LOCAL_INCLUDES, LOCAL_LIBS, and update CFLAGS and LDFLAGS to include argon2 library paths.

### Why:
- LOCAL_INCLUDES: Tells compiler where to find argon2.h header
- LOCAL_LIBS: Tells linker where to find and link the argon2 library
- CFLAGS += adds include path to compilation
- LDFLAGS includes library path for linking

### Concepts:
- `-I directory`: Include search path
- `-L directory`: Library search path  
- `-largon2`: Link the argon2 library
- `+=`: Append to variable
- LDFLAGS: Linker flags (different from CFLAGS)

### Status: ✅ COMPLETED

---

## Step 5: Add Makefile targets (all, vargon, vargon.o) ✅

### What to do:
Add the all, vargon, and vargon.o targets with proper dependencies and build commands.

### Why:
- all: Makes vargon the default target
- vargon: Links object file into executable
- vargon.o: Compiles source with dependencies on .c and .h files

### Concepts:
- Makefile targets: `target: dependencies` syntax
- Tab indentation required for commands
- `-c`: Compile only (don't link)
- `-o`: Specify output filename
- Dependencies ensure rebuilds when files change

### Status: ✅ COMPLETED

---

## Step 6: Add clean target to Makefile ✅

### What to do:
Add a clean target that removes executables, object files, and editor backup files.

### Why:
- Removes build artifacts (executable, .o files)
- Removes editor backup files (*~ from emacs, \#* from vi)
- Required by assignment instructions

### Concepts:
- `clean` target: Standard Makefile convention for cleanup
- `rm -f`: Remove files, don't error if missing
- Wildcards: `*` matches any characters
- Escaping: `\#` escapes # so it's not treated as comment

### Status: ✅ COMPLETED

---

## Step 7: Fix unused parameter warnings ✅

### What to do:
Add `(void)argc;` and `(void)argv;` at the start of main() to suppress unused parameter warnings.

### Why:
- `-Werror` treats warnings as errors, so we must fix all warnings
- argc/argv are required by main() signature but not used yet
- `(void)variable;` is standard way to mark parameters as intentionally unused

### Concepts:
- Unused parameter warnings: Compiler warns when function parameters aren't used
- `(void)variable;`: Explicitly "uses" variable by casting to void, suppressing warning
- We'll use argc/argv later for command-line parsing

### Status: ✅ COMPLETED - Makefile and basic compilation working!

---

## Step 8: Add structure to hold command-line options ✅

### What to do:
Add options_t structure to vargon.h with all command-line option fields.

### Why:
- Centralizes all command-line options in one structure
- Makes it easy to pass options to functions
- Header guards prevent multiple inclusion
- Clear field names match command-line options

### Concepts:
- Structure (struct): Groups related data together
- typedef: Creates type alias (options_t)
- Header guards (#ifndef): Prevents multiple inclusion
- NULL: Indicates optional values

### Status: ✅ COMPLETED

---

## Step 9: Initialize options structure and add getopt setup ✅

### What to do:
Initialize options_t structure with {0}, set default values, and declare opt variable for getopt.

### Why:
- {0} initializes all structure fields to 0/NULL
- Sets default values (1 thread, no verbose, no nice)
- Prepares for getopt parsing in next step

### Concepts:
- Structure initialization: {0} sets all fields to zero/NULL
- Default values: Set before parsing so correct if options not provided
- Temporary (void) statements: Suppress warnings until variables are used

### Status: ✅ COMPLETED

---

## Step 10: Add getopt loop to parse -H and -P options ✅

### What to do:
Add getopt() loop with switch statement to parse -H and -P command-line options.

### Why:
- Assignment explicitly requires parsing command line with getopt()
- -H and -P are required options (hash file and password file)
- getopt() is standard way to parse command-line arguments
- Sets up structure for adding other options

### Concepts:
- getopt(): Standard function for parsing command-line arguments
- Option string: "H:P:..." - letters are options, : means option takes argument
- optarg: Global variable containing argument for current option
- switch statement: Efficient way to handle multiple cases
- Return -1: getopt() returns -1 when no more options

### Status: ✅ COMPLETED

---

## Step 11: Add remaining command-line options (-o, -t, -v, -h, -n) ✅

### What to do:
Add cases for -o, -t, -v, -h, and -n options in the switch statement.

### Why:
- -o: Sets output file (optional, NULL means stdout)
- -t: Sets number of threads (uses atoi() to convert string to int)
- -v: Sets verbose flag to 1
- -h: Help option (returns 0 for now)
- -n: Sets nice flag to 1

### Concepts:
- atoi(): Converts string to integer
- Flag options: -v, -h, -n don't take arguments
- Value options: -o, -t take arguments
- All command-line options now parsed

### Status: ✅ COMPLETED

---

## Step 12: Validate required options and add error checking ✅

### What to do:
Add validation checks after getopt loop to ensure -H and -P options are provided.

### Why:
- -H and -P are required options (per assignment instructions)
- Validates that user provided both required files
- Prints error to stderr (standard for error messages)
- Returns 1 to indicate error

### Concepts:
- NULL check: Verifies required options were provided
- fprintf(stderr, ...): Prints to standard error
- Return 1: Indicates program error (0 = success)
- Error messages should be clear and helpful

### Status: ✅ COMPLETED

---

## Step 13: Implement help text for -h option ✅

### What to do:
Add print_help() function and update -h case to call it.

### Why:
- Assignment requires help text for -h option
- Must go to stderr (per assignment instructions)
- static function limits visibility to current file
- Clear usage information helps users

### Concepts:
- static function: Limits visibility to current file
- fprintf(stderr, ...): Prints to standard error (required)
- Help text should show all options clearly
- Return 0: Help is not an error

### Status: ✅ COMPLETED

---

## Step 14: Implement nice() function call for -n option ✅

### What to do:
Add nice(10) call after validation if nice_flag is set.

### Why:
- Assignment requires -n to call nice(10) to lower process priority
- nice() returns -1 on error
- Warning message if it fails (non-fatal)
- Being a "good citizen" by lowering priority

### Concepts:
- nice(): System call to change process priority
- nice(10): Increases nice value by 10, making process less likely to be scheduled
- Error handling: Check return value
- Non-fatal: If nice() fails, we continue

### Status: ✅ COMPLETED

---

## Step 15: Open and read hash file (single-threaded version) ✅

### What to do:
Add code to open and read the hash file, counting lines to verify it works.

### Why:
- Opens hash file for reading
- Error handling if file cannot be opened
- Reads file line by line (each line is one hash)
- Counts hashes to verify file reading works
- Closes file when done

### Concepts:
- fopen(): Opens a file (returns NULL on error)
- fgets(): Reads one line from file (returns NULL on EOF)
- fclose(): Closes file (important to free resources)
- C90 compatibility: All variable declarations must be at top of function

### Status: ✅ COMPLETED

---

## Step 16: Store hashes in memory (array of strings) ✅

### What to do:
Modify hash file reading to store hashes in memory using two-pass approach.

### Why:
- Two-pass approach: Count first, then allocate exact memory needed
- Store hashes in memory so we can access them multiple times
- Each hash needs its own memory allocation
- Remove newline characters with strcspn()

### Concepts:
- malloc(): Allocates memory on heap
- Array of strings: char **hashes is pointer to array of char pointers
- strcspn(): Finds first occurrence of any character in set (removes newline)
- Two-pass reading: Count first, then read
- C90: All variable declarations must be at top of function

### Status: ✅ COMPLETED

---

## Step 17: Read password file and implement basic password cracking loop ✅

### What to do:
Add code to read password file, open output file, and implement password cracking loop using argon2_verify().

### Why:
- Reads password file line by line
- Opens output file if specified, otherwise uses stdout
- Tries each password against all hashes
- Uses argon2_verify() from argon2 library (reference: argon_ex/argon2_example.c)
- Outputs CRACKED messages in required format
- Properly closes files and frees memory

### Concepts:
- argon2_verify(): Function from argon2 library
- Argon2_id: Algorithm type constant
- ARGON2_OK: Return value when password matches hash
- Nested loops: Outer loop for passwords, inner loop for hashes
- Memory cleanup: Free allocated memory before returning on error
- C90: All variable declarations must be at top of function

### Status: ✅ COMPLETED - Single-threaded password cracking working!

---

## Step 18: Add FAILED output for uncracked hashes ✅

### What to do:
Add tracking array to mark cracked hashes, skip already-cracked hashes, and output FAILED for uncracked hashes.

### Why:
- Assignment requires "*** FAILED" output for uncracked hashes
- Tracking array prevents re-checking already cracked hashes
- Outputs FAILED after trying all passwords
- Frees all allocated memory

### Concepts:
- calloc(): Allocates and zeros memory (perfect for tracking array)
- Tracking array: Boolean array to mark which hashes are cracked
- Early exit: Skip already-cracked hashes for efficiency
- Memory cleanup: Free all allocated memory before program ends

### Status: ✅ COMPLETED - Single-threaded version working!

---

## Step 19: Add thread data structures to vargon.h ✅

### What to do:
Add shared_data_t and thread_data_t structures to vargon.h.

### Why:
- shared_data_t: Holds data shared between threads (hashes, passwords, output file, mutex)
- thread_data_t: Holds per-thread data (ID, statistics, timing)
- pthread_mutex_t: Protects shared data from race conditions
- Dynamic load balancing: next_hash_idx and next_password_idx for work queue pattern

### Status: ✅ COMPLETED

---

## Step 20: Create thread worker function skeleton ✅

### What to do:
Add thread_worker() function that will be called by each thread.

### Why:
- Thread entry point: Each thread calls this function
- void *arg: Receives thread_data_t pointer
- Timing: Records start and end times for statistics
- Skeleton: Placeholder for cracking logic

### Status: ✅ COMPLETED

---

## Step 21: Implement dynamic load balancing in thread worker


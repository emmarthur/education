# Point Deduction Checklist - Lab 4

## CRITICAL - Will Result in ZERO Grade:
1. **Using `system()` function** (lines 130-131, 189-190)
   - ❌ DO NOT use `system()` function anywhere in your code
   - ✅ Use `fork()` and `exec()` family functions instead

## Major Point Deductions:

### Makefile Issues:
2. **No Makefile** (line 17-18)
   - ❌ Missing Makefile = zero grade
   - ✅ Must have Makefile that builds psush

3. **Compiler Warnings** (line 19-20)
   - ❌ **20% deduction for EACH warning**
   - ✅ Code must compile with NO warnings
   - ✅ Must use all required compiler flags: `-g -Wall -Wshadow -Wunreachable-code -Wredundant-decls -Wmissing-declarations -Wold-style-definition -Wmissing-prototypes -Wdeclaration-after-statement -Wno-return-local-addr -Wuninitialized -Wextra -Wunused -Werror`
   - ✅ Do NOT use `-std=...` options (line 20-21)

4. **Memory Leaks** (lines 98-99, 126, 186)
   - ❌ **20% deduction for any memory leaks**
   - ✅ Must test with `valgrind` to identify and eliminate ALL memory leaks
   - ✅ Free all `malloc()` allocations
   - ✅ Free strings returned by `getcwd(NULL, 0)` and `get_hostname()`
   - ✅ Free history entries when removed

5. **Zombie/Orphan Processes** (lines 127, 187-188)
   - ❌ **20% deduction for any zombie or orphan processes**
   - ✅ Must call `wait()` for all child processes
   - ✅ No background processes (no `&` support needed)

## Format Requirements (Must Be Exact):

6. **Program Name** (lines 102, 160)
   - ❌ Program must be named exactly `psush`
   - ✅ Executable must be `psush`

7. **Prompt Format** (lines 70-79)
   - ❌ Must match exact format:
     ```
     PSUsh current-working-directory
     user-name@system-name # 
     ```
   - ✅ Note: "PSUsh" (capital PSU, lowercase sh)
   - ✅ Two lines: directory on first line, user@host on second line
   - ✅ Only show prompt if stdout is a tty (use `isatty()`)

8. **cwd Command Output** (line 56)
   - ❌ Must be exact format: `cwd: /u/rchaney`
   - ✅ Format: `cwd: <path>` (no extra spaces, no newline before)

9. **Signal Handling Output** (line 94)
   - ❌ Must be exact format: `child process killed <pid>`
   - ✅ Format: `child process killed <pid>` followed by newline
   - ✅ Use `printf("child process killed %d\n", pid);`

## Functional Requirements:

10. **Built-in Commands Cannot Have Redirection** (lines 37-38, 105-106)
    - ❌ Built-in commands (bye, cd, cwd, history, echo) must NOT support redirection
    - ✅ They appear "without any form of pipe or redirection"

11. **Redirection Format** (lines 112-122)
    - ✅ `<` and `>` will ALWAYS have spaces around them
    - ✅ You don't need to handle: `>file`, `<file`, `>file<file` (instructor won't test these)

12. **Pipeline Redirection Rules** (Part 2 - lines 177-180)
    - ✅ stdin redirection (`<`) only valid for leftmost command
    - ✅ stdout redirection (`>`) only valid for rightmost command

## Testing Requirements:

13. **Valgrind Testing** (line 98-99)
    - ✅ Must test with `valgrind` before submission
    - ✅ Command: `valgrind --leak-check=full ./psush`
    - ✅ Must have zero memory leaks

14. **Zombie Process Testing** (line 127)
    - ✅ Test with `ps` or `ps aux` to check for zombie processes
    - ✅ No `<defunct>` processes should appear

## Submission Requirements:

15. **File Format** (lines 3-4)
    - ✅ Submit single gzipped tar file
    - ✅ Must contain: all `*.c` files, all `*.h` files, and `Makefile`
    - ✅ No compiled files (`.o`, executables) should be included

## Code Style:

16. **Good Programming Style** (line 128)
    - ✅ Clean, readable code
    - ✅ Proper indentation
    - ✅ Meaningful variable names
    - ✅ Comments where appropriate

## Current Status Check:

### ✅ Completed:
- Makefile with all required targets and flags
- Program named `psush`
- Correct prompt format
- All built-in commands (bye, cd, cwd, echo, history)
- External commands (fork/exec)
- Redirection (stdin/stdout)
- Signal handling (Control-C)
- cwd output format correct
- Signal output format correct

### ⚠️ Need to Verify:
- **Memory leaks**: Run `valgrind --leak-check=full ./psush` and test thoroughly
- **Zombie processes**: Check with `ps` after running commands
- **No compiler warnings**: Run `make clean && make` and verify zero warnings
- **No use of system()**: Search codebase for `system(`

### ❌ Not Yet Implemented:
- Part 2: Pipeline support

## Recommended Testing Commands:

```bash
# Test for memory leaks
valgrind --leak-check=full --show-leak-kinds=all ./psush

# Test for zombie processes (run psush, execute some commands, then check)
ps aux | grep psush

# Test compilation with all warnings
make clean
make

# Test all built-in commands
# Test external commands
# Test redirection
# Test signal handling
```




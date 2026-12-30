# Lab 5 Step-by-Step Notes

## Step 1a: Add the shebang line
**What to add:** `#!/bin/bash` as the first line

**Explanation:** The shebang (`#!`) tells the system which interpreter to use when executing the script. `/bin/bash` means "run this script using the bash shell". This must be the very first line of the file (no blank lines before it) for the system to recognize it.

**Lab Instructions Reference:** This is a standard bash scripting requirement (not explicitly stated in the lab, but necessary for any bash script to be executable).

---

## Step 1b: Initialize the BEGIN variable
**What to add:** `BEGIN=0`

**Explanation:** This initializes a variable called `BEGIN` to 0. We use 0 as a sentinel value to detect whether the user provided the `-b` option. If it stays 0, we'll know no `-b` was given and we'll use the default value of 1 later.

**Lab Instructions Reference:** See instruction #8 (lines 107-110): "I recommend that you create variables and initialize them with a value that makes it easy to determine of the value has been changed when processing the command line. I had a fondness for the value zero. Good names for the variables might be: BEGIN, END, and VERBOSE."

---

## Step 1c: Initialize the END variable
**What to add:** `END=0`

**Explanation:** This initializes a variable called `END` to 0. We use 0 as a sentinel value to detect whether the user provided the `-e` option. If it stays 0, we'll know no `-e` was given and we'll use the default value of 10 later.

**Lab Instructions Reference:** Same as Step 1b — instruction #8 (lines 107-110) recommends initializing variables to 0. Also see requirement #2 (lines 68-72): "If the -e option is not specified, the default value of 10 should be used for the end value and continue."

---

## Step 1d: Initialize the VERBOSE variable
**What to add:** `VERBOSE=0`

**Explanation:** This initializes a variable called `VERBOSE` to 0. We use 0 to mean "not verbose" and 1 to mean "verbose mode". When the user provides the `-v` option, we'll set this to 1 later.

**Lab Instructions Reference:** Same as Step 1b — instruction #8 (lines 107-110) recommends initializing variables to 0. Also see Table 2 (lines 55-64): The `-v` option enables verbose mode where "additional info should be printed for commands that fail."

---

## Step 1e: Create the show_help function
**What to add:** A function called `show_help` that displays the help message and exits

**Explanation:** This function displays the help message with the script usage and today's date, then exits with status 0. The `$(date)` uses command substitution to run the `date` command and insert its output into the echo statement. This function will be called when the user uses `-h` or when neither `-b` nor `-e` is provided.

**Lab Instructions Reference:** See requirement #6 (lines 80-84): "When the –h command line is given, your script should call a function called show_help that displays the following message and then exits with value 0 (with the date shown as today's date):"

---

## Step 2a: Start the getopts loop
**What to add:** `while getopts "hb:e:v" opt; do`

**Explanation:** This starts a `while` loop that processes command-line options. `getopts` is a bash built-in that parses options. The string `"hb:e:v"` defines the options: `h` (no argument), `b:` (requires an argument - note the colon), `e:` (requires an argument), `v` (no argument). The colon after `b` and `e` means they take arguments. The `opt` variable will hold the current option being processed.

**Lab Instructions Reference:** See instruction #9 (lines 111-115): "Focus first on handling the command line options (using getopt or getopts (BTW, I STRONGLY recommend getopts over getopt for this))". Also see Table 2 (lines 55-64) for the four command-line options.

---

## Step 2b: Add the case statement
**What to add:** `case $opt in` (indented inside the while loop)

**Explanation:** The `case` statement matches the current option (`$opt`) against different patterns. Each option (`h`, `b`, `e`, `v`) will have its own case branch. This line should be indented (typically 4 spaces or a tab) since it's inside the `while` loop.

**Lab Instructions Reference:** This is standard bash syntax for handling multiple options in a getopts loop. We'll handle each option from Table 2 (lines 55-64) in separate case branches.

---

## Step 2c: Add the case for the -h option
**What to add:** 
```bash
        h)
            show_help
            ;;
```

**Explanation:** This handles the `-h` option. When the user provides `-h`, it calls the `show_help` function we created earlier. The `;;` ends this case branch. The `h)` pattern matches when `$opt` equals `h`. Note the indentation - the `h)` should be indented more than the `case` line, and the `show_help` call should be indented more than `h)`.

**Lab Instructions Reference:** See Table 2 (line 56): "-h: Output a help message and exit with value 0." Also see requirement #6 (lines 80-84) which specifies calling `show_help` when `-h` is given.

---

## Step 2d: Add the case for the -b option
**What to add:**
```bash
        b)
            BEGIN=$OPTARG
            ;;
```

**Explanation:** This handles the `-b` option. When the user provides `-b` with a value (e.g., `-b 5`), `$OPTARG` contains that value. We assign it to `BEGIN`. The `;;` ends this case branch.

**Lab Instructions Reference:** See Table 2 (line 58): "-b <begin value>: Specified the begin value for the test." Also see requirement #3 (lines 73-76) which discusses handling the `-b` option.

---

## Step 2e: Add the case for the -e option
**What to add:**
```bash
        e)
            END=$OPTARG
            ;;
```

**Explanation:** This handles the `-e` option. When the user provides `-e` with a value (e.g., `-e 10`), `$OPTARG` contains that value. We assign it to `END`. The `;;` ends this case branch.

**Lab Instructions Reference:** See Table 2 (line 57): "-e <end value>: Specified the end value for the test." Also see requirement #2 (lines 68-72) which discusses handling the `-e` option.

---

## Step 2f: Add the case for the -v option
**What to add:**
```bash
        v)
            VERBOSE=1
            ;;
```

**Explanation:** This handles the `-v` option. When the user provides `-v`, we set `VERBOSE` to 1 to enable verbose mode. Later, we'll check this variable to decide whether to print additional information for failed commands. The `;;` ends this case branch.

**Lab Instructions Reference:** See Table 2 (lines 59-63): "-v: Run in verbose mode – additional info should be printed for commands that fail."

---

## Step 3a: Add validation - check if neither -b nor -e were specified
**What to add:**
```bash
# Check if neither -b nor -e were specified
if [ $BEGIN -eq 0 ] && [ $END -eq 0 ]; then
    show_help
fi
```

**Explanation:** This checks if both `BEGIN` and `END` are still 0 (their initial values). If neither `-b` nor `-e` were provided, both will still be 0, so we call `show_help` and exit (since `show_help` calls `exit 0`).

**Lab Instructions Reference:** See requirement #1 (lines 66-67): "If neither the -b nor the -e options are specified on the command line, your script should behave as if the -h option was specified."

---

## Step 3b: Set default for END if not specified or invalid
**What to add:**
```bash
# Set default for END if not specified or invalid
if [ $END -eq 0 ] || [ $END -lt 1 ]; then
    END=10
fi
```

**Explanation:** This checks if `END` is still 0 (not provided) or less than 1 (invalid). If so, set it to the default value of 10. The `||` means "OR" - if either condition is true, we set END to 10.

**Lab Instructions Reference:** See requirement #2 (lines 68-72): "If the -e option is not specified, the default value of 10 should be used for the end value and continue. If the value given with –e is less than 1, then set the end value to 10 and continue."

---

## Step 3c: Set default for BEGIN if not specified or invalid
**What to add:**
```bash
# Set default for BEGIN if not specified or invalid
if [ $BEGIN -eq 0 ] || [ $BEGIN -lt 1 ]; then
    BEGIN=1
fi
```

**Explanation:** This checks if `BEGIN` is still 0 (not provided) or less than 1 (invalid). If so, set it to the default value of 1. The `||` means "OR" - if either condition is true, we set BEGIN to 1.

**Lab Instructions Reference:** See requirement #3 (lines 73-76): "If the -b option is not specified, the default begin value of 1 (one) should be used and continue. If the value given with –b is less than 1 (one), set the begin value to 1 (one) and continue."

---

## Step 3d: Check if BEGIN is greater than END
**What to add:**
```bash
# Check if BEGIN is greater than END
if [ $BEGIN -gt $END ]; then
    show_help
    exit 1
fi
```

**Explanation:** This checks if `BEGIN` is greater than `END` (e.g., `-b 10 -e 5`). If so, call `show_help` to display the help message, then exit with status 1 (not 0) to indicate an error.

**Lab Instructions Reference:** See requirement #5 (lines 78-79): "If the value specified with -b is greater than the value given with -e, call the show_help function and exit."

---

## Step 4a: Start the main loop to run hydra
**What to add:**
```bash
# Main loop to run hydra for each number from BEGIN to END
for (( num=$BEGIN; num<=$END; num++ )); do
```

**Explanation:** This starts a C-style `for` loop that iterates from `BEGIN` to `END` (inclusive). The variable `num` will hold the current number being tested. The syntax `(( num=$BEGIN; num<=$END; num++ ))` is a C-style for loop in bash.

**Lab Instructions Reference:** See the pseudo-code (lines 42-46) and instruction #12 (lines 121-124): "Now just write a loop that runs the test program (hydra), captures and tests its exit status, and displays a message about success or other."

---

## Step 4b: Run hydra and capture its exit status
**What to add:**
```bash
    ./hydra $num > /dev/null 2>&1
    exit_status=$?
```

**Explanation:** This runs `./hydra` with the current number `$num`. The `> /dev/null 2>&1` redirects all output (stdout and stderr) to `/dev/null` so we only see our script's output. `$?` is the special variable that contains the exit status of the last command. We store it in `exit_status`.

**Lab Instructions Reference:** See line 31: "Do you remember the special shell variable that contains the exit status of the program?" The special variable is `$?`. Also see Table 1 (lines 18-30) for the exit status meanings.

---

## Step 4c: Check for success and print success message
**What to add:**
```bash
    if [ $exit_status -eq 0 ]; then
        echo "    $num was successful"
    fi
```

**Explanation:** If the exit status is 0 (success), print the success message. The `$num` is the current number being tested. The leading spaces match the test case format.

**Lab Instructions Reference:** See the pseudo-code (lines 43-45) and Test Case 2-4 (lines 143-155) which show the success message format.

---

## Step 5a: Print begin/end values in verbose mode
**What to add:**
```bash
# Print begin/end values in verbose mode
if [ $VERBOSE -eq 1 ]; then
    echo "Begin value = $BEGIN    End value = $END"
fi
```

**Explanation:** If verbose mode is enabled (`VERBOSE=1`), print the begin and end values before running the tests. This matches the test case output.

**Lab Instructions Reference:** See Test Case 5 (lines 157-162): When `-v` is used, it shows "Begin value = 1    End value = 4" before the test results.

---

## Step 5b: Add verbose mode handling for failures
**What to add:** Replace the simple `if` with:
```bash
    if [ $exit_status -eq 0 ]; then
        echo "    $num was successful"
    elif [ $VERBOSE -eq 1 ]; then
        echo "    $num returned $exit_status"
    fi
```

**Explanation:** If the exit status is 0, print the success message. Otherwise, if verbose mode is enabled, print the failure message with the exit status. The `elif` means "else if" - if it's not successful AND verbose mode is on, print the failure info.

**Lab Instructions Reference:** See Test Case 5 (lines 159, 162): In verbose mode, failures show "1 returned 2" and "4 returned 3", while successes still show "was successful".


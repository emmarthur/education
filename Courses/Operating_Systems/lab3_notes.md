# Lab 3 Step-by-Step Notes

## Step 1: Create count_args.bash with shebang

**Command:**
```bash
echo '#!/bin/bash' > count_args.bash
```

**Explanation:**
This creates the file with the shebang (`#!/bin/bash`), which tells the system to run the script with bash. It's the first line of any bash script.

## Step 2: Add check for 0 arguments

**Code to add:**
```bash
if [ $# -eq 0 ]; then
    exit 1
fi
```

**Explanation:**
We need to check the number of command-line arguments. In bash, `$#` is a special variable that holds the number of arguments passed to the script. `-eq` is a comparison operator that checks for equality. If there are 0 arguments (`$# -eq 0`), we exit with code 1 as required by the instructions.

## Step 3: Add check for 1 argument

**Code to add:**
```bash
if [ $# -eq 1 ]; then
    exit 2
fi
```

**Explanation:**
Now we check if there is exactly 1 argument. If `$#` equals 1, we exit with code 2 as specified in the requirements. This goes after the first `if` block.

## Step 4: Add check for 2 arguments

**Code to add:**
```bash
if [ $# -eq 2 ]; then
    exit 0
fi
```

**Explanation:**
Now we check if there are exactly 2 arguments. If `$#` equals 2, we exit with code 0 (which means success in Unix/Linux). This goes after the second `if` block.

## Step 5: Add check for any other number of arguments

**Code to add:**
```bash
exit 3
```

**Explanation:**
After checking for 0, 1, and 2 arguments, if we reach this point, it means there are 3 or more arguments. According to the requirements, any other number of arguments should cause an exit value of 3. We don't need an `if` statement here because if the script reaches this line, it means none of the previous conditions were met, so we can just exit with code 3 directly.

## Step 6: Test count_args.bash

**Commands to run:**
```bash
chmod +x count_args.bash
./count_args.bash
echo $?
./count_args.bash hello
echo $?
./count_args.bash hello world
echo $?
./count_args.bash a b c
echo $?
```

**Explanation:**
Before we can run the script, we need to make it executable with `chmod +x`. Then we test it with different numbers of arguments:
- No arguments → should exit with code 1
- 1 argument → should exit with code 2
- 2 arguments → should exit with code 0
- 3+ arguments → should exit with code 3

The `echo $?` command prints the exit code of the previous command, so we can verify the script is working correctly.

---

## Part 2: Creating primes.bash

## Step 7: Create primes.bash with shebang

**Command:**
```bash
echo '#!/bin/bash' > primes.bash
```

**Explanation:**
We're creating the second script file. This script will use `count_args.bash` to detect if an argument was provided, and then use the `factor` command to find prime numbers.

## Step 8: Explore the factor command output

**Command:**
```bash
factor 3 4 5 6 7 8 9 10 11
```

**Output observed:**
- Prime numbers (3, 5, 7, 11): Have exactly 2 words/columns (the number and itself)
- Composite numbers (4, 6, 8, 9, 10): Have 3+ words/columns (the number and its factors)

**Key insight:** We can identify a prime number by checking if the `factor` output has exactly 2 words!

## Step 9: Set the upper bound using count_args.bash

**Code to add:**
```bash
if [ $(./count_args.bash "$@") -eq 2 ]; then
    upper=$1
else
    upper=100
fi
```

**Explanation:**
We need to determine the upper bound. When `primes.bash` is called with 1 argument, `count_args.bash` will return exit code 2 (from the requirements). So if `count_args.bash "$@"` returns 2, we use `$1` (the first argument to primes.bash) as the upper bound. Otherwise, we default to 100.

**Note:** `"$@"` in bash expands to all the arguments that were passed to `primes.bash`. When we call `./count_args.bash "$@"`, we're passing those same arguments to `count_args.bash`, which counts them and returns an exit code.

**Example:**
- If you run `./primes.bash 1000`, then `primes.bash` receives 1 argument (`1000`)
- Inside `primes.bash`, `"$@"` expands to `1000`
- So `./count_args.bash "$@"` becomes `./count_args.bash 1000`
- `count_args.bash` counts its arguments (1 argument) and exits with code 2
- We check if the exit code is 2, meaning `primes.bash` had 1 argument, so we use `$1` (which is `1000`) as the upper bound

If you run `./primes.bash` with no arguments:
- `"$@"` expands to nothing
- `./count_args.bash "$@"` becomes `./count_args.bash` (no arguments)
- `count_args.bash` exits with code 1
- We default to `upper=100`

## Step 10: Add loop to check numbers from 2 to upper bound

**Code to add:**
```bash
for num in $(seq 2 $upper); do
    words=$(factor $num | wc -w)
    if [ $words -eq 2 ]; then
        echo $num
    fi
done
```

**Explanation:**
We need to check each number from 2 to the upper bound. `seq 2 $upper` generates numbers 2, 3, 4, ..., up to `$upper`. For each number, we run `factor $num` and count the words with `wc -w`. If there are exactly 2 words, it's prime, so we print it.

**Breakdown:**
- `seq 2 $upper` → generates numbers from 2 to upper bound
- `factor $num` → runs factor on the current number
- `wc -w` → counts words in the output
- If `words -eq 2` → it's prime, so we print it

**Important:** In bash, variable assignment cannot have spaces around the equals sign. Use `words=$(...)` not `words = $(...)`.

## Step 11: Fix exit code capture

**Problem:** The original code `$(./count_args.bash "$@")` was trying to capture stdout, but `count_args.bash` doesn't output anything - it only sets exit codes. This caused an error.

**Fix:**
```bash
./count_args.bash "$@"
if [ $? -eq 2 ]; then
    upper=$1
else
    upper=100
fi
```

**Explanation:**
Instead of using `$()` to capture output, we run `count_args.bash` first, then check `$?` which is a special variable that holds the exit code of the previous command. This way we properly check the exit code.

## Step 12: Test primes.bash

**Commands to run:**
```bash
chmod +x primes.bash
./primes.bash | head -20
./primes.bash 50
```

**Explanation:**
First, make the script executable with `chmod +x`. Then test it:
- `./primes.bash` with no arguments should show primes from 2 to 100 (default)
- `./primes.bash 50` with 1 argument should show primes from 2 to 50

The `head -20` command shows only the first 20 lines of output so we can verify it's working.

---

## ✅ Completion Summary

Both scripts are now complete and working correctly!

**count_args.bash:**
- Returns exit code based on number of arguments (0→1, 1→2, 2→0, 3+→3)

**primes.bash:**
- Uses `count_args.bash` to detect if an argument was provided
- Default upper bound is 100, or uses command-line argument if provided
- Uses `factor` command to identify prime numbers (by checking if output has exactly 2 words)
- Outputs all prime numbers from 2 to the upper bound

Both scripts meet all the requirements from the lab instructions!


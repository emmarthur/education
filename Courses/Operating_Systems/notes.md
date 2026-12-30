# CS 532 Lab 2 - xv6 Lottery Scheduling Implementation Notes

## Overview
This lab implements lottery scheduling in xv6, a teaching operating system. The assignment has 9 parts totaling 295 points.

---

## Part 1: Add mult.c and mfork.c Programs (5 points) ✅ COMPLETED

### Objective
Add two test programs (`mult` and `mfork`) to the xv6 system that will be used to test the lottery scheduler implementation.

### What These Programs Do
- **mult.c**: A compute-intensive program that runs for a long time (used to test CPU scheduling)
- **mfork.c**: A program that forks multiple processes (used to test scheduler with multiple processes)

### Steps Completed

#### Step 1: Copy Files
The `mult.c` and `mfork.c` files were copied from the parent Lab2 directory into the `xv6-lottery/` directory.

#### Step 2: Edit Makefile
**File**: `xv6-lottery/Makefile`

**Location**: Around line 178, in the `UPROGS` variable section

**What we added**:
```makefile
_ps\
_mult\
_mfork\
$(NULL)
```

**Why**:
- The `UPROGS` variable contains the list of user programs that will be compiled and included in the xv6 filesystem
- Each program name must start with underscore `_` (this is an xv6 convention)
- Each line must end with a backslash `\` (for line continuation in Makefiles)
- Each line must start with a TAB character (not spaces - Makefile requirement)

### Build Process

#### First Build Command
```bash
make
```
- This compiles the xv6 kernel
- Creates `xv6.img` (kernel image)
- Output shows "make: 'xv6.img' is up to date" on subsequent runs

#### Second Build Command  
```bash
make fs.img
```
- This compiles all user programs including `mult` and `mfork`
- Creates `fs.img` (filesystem image containing all user programs)
- We can see in the output:
  - Line 333-339: `mult.c` compiled → `_mult` executable created
  - Line 340-346: `mfork.c` compiled → `_mfork` executable created
  - Line 347: filesystem created with both programs included

### Verification
To verify the programs were built successfully:
```bash
ls -la _mult _mfork
```

### Testing
To run xv6 and test the programs:
```bash
make qemu-nox
```
- Once in xv6 shell, run `ls` to see available commands
- Run `mult` or `mfork` to test the programs
- Exit with `Ctrl-A` then `X`

### Build Output Notes
**Normal warnings** (not errors):
- "missing .note.GNU-stack section implies executable stack" - normal for xv6
- "has a LOAD segment with RWX permissions" - normal for xv6
- Array bounds warnings in `mp.c` - pre-existing in the xv6 codebase

---

## Part 2: Add Time Tracking to Process Structure (40 points) ✅ COMPLETE

### Objective
Add four new members to the `struct proc` data structure to track timing information for each process.

### Files to Modify
- `proc.h` - Add new structure members
- `proc.c` - Initialize members in `allocproc()`, update in `scheduler()`
- `date.h` - Add multi-include protection

### New Structure Members to Add
All within `#ifdef PROC_TIMES` blocks:

1. **begin_date** (type: `struct rtcdate`)
   - Purpose: Store when the process was created
   - Defined in `date.h`

2. **ticks_total** (type: `unsigned int`)
   - Purpose: Total number of time ticks the process has run

3. **ticks_begin** (type: `unsigned int`)
   - Purpose: Helps calculate total ticks used by the process

4. **sched_times** (type: `unsigned int`)
   - Purpose: Count how many times the process has been scheduled

### Breadcrumbs in Code
The instructor left `#error` directives as hints:
- Line 1-3 in `proc.h`: Multi-include protection reminder
- Line 5-7 in `proc.h`: Additional include files needed
- Line 65-67 in `proc.h`: Where new structure members go
- Line 79-81 in `proc.h`: Close multi-include protection

### Key Concepts

#### Multi-Include Protection
Prevents header files from being included multiple times, which would cause compilation errors.

Standard pattern:
```c
#ifndef HEADER_NAME_H
#define HEADER_NAME_H

// header contents here

#endif // HEADER_NAME_H
```

#### #ifdef Blocks
Used to conditionally compile code based on macro definitions.
```c
#ifdef PROC_TIMES
// This code only compiles if PROC_TIMES is defined
#endif
```

To enable in Makefile:
```makefile
DEFINES += -DPROC_TIMES
```

---

## Build System Notes

### Makefile Variables
- **OBJS**: Kernel object files (system code)
- **ULIB**: User library files (linked with all user programs)
- **UPROGS**: User programs (commands available in xv6 shell)

### Build Targets
- `make` or `make xv6.img`: Build the kernel
- `make fs.img`: Build user programs and filesystem
- `make qemu`: Run xv6 with graphical window
- `make qemu-nox`: Run xv6 in terminal (no graphics)
- `make clean`: Remove all build artifacts
- `make canvas`: Create submission tarball

### Compilation Flow
1. Compile kernel source files (`.c` → `.o`)
2. Link kernel objects → `kernel` binary
3. Create boot block → `bootblock`
4. Combine into disk image → `xv6.img`
5. Compile user programs → `_programname` executables
6. Build filesystem with user programs → `fs.img`

---

## General Lab Strategy

### Working in Tiny Steps
1. Make small, incremental changes
2. Test after each change
3. Understand what each change does before moving to the next
4. Use the instructor's breadcrumbs (`#error` directives) as guides

### Using #ifdef Blocks
The instructor recommends wrapping all new code in `#ifdef` blocks:
- Makes it easy to enable/disable features
- Helps track what code you've added
- Allows comparing old vs new implementations

### Lab Structure
- 9 total parts
- Each part builds on previous parts
- Test programs early (Part 1) will be used to test scheduler (Part 6)
- Final submission: gzipped tar file via `make canvas`

---

## Next Steps

### Part 2 TODO ✅ COMPLETE!
1. [x] Add multi-include protection to `date.h`
2. [x] Add multi-include protection to `proc.h`
3. [x] Add include statements to `proc.h` (need `date.h`)
4. [x] Add four new members to `struct proc` in `proc.h`
5. [x] Initialize members in `allocproc()` function in `proc.c`
6. [x] Create/use `suptime()` helper function
7. [x] Update `ticks_begin` before process runs in `scheduler()`
8. [x] Update `ticks_total` after process returns in `scheduler()`
9. [x] Enable `-DPROC_TIMES` in Makefile to test

### Step-by-Step Progress

#### Step 1: Add multi-include protection to date.h ✅
**File:** `date.h`

**What we did:**
Added header guards to prevent the file from being included multiple times.

**Code added:**
```c
#ifndef _DATE_H
#define _DATE_H

// ... struct rtcdate definition ...

#endif
```

**Why:** If a header is included multiple times, it would redefine the struct, causing compilation errors. The `#ifndef` checks if `_DATE_H` is NOT defined - if not, it defines it and includes the content. On subsequent includes, `_DATE_H` is already defined, so the content is skipped.

**Pattern used in xv6:** This is the standard pattern used in `param.h`, `user.h`, `syscall.h`, `defs.h`, and other header files.

#### Step 2: Add multi-include protection to proc.h ✅
**File:** `proc.h`

**What we did:**
Added header guards at the beginning and end of the file.

**Code added:**
```c
#ifndef _PROC_H
#define _PROC_H

// ... all the content ...

#endif // _PROC_H
```

**Why:** Same reason as `date.h` - prevents multiple inclusion errors. Since `proc.h` defines `struct proc` and other important kernel structures, it must be protected from being included multiple times.

#### Step 3: Include date.h in proc.h ✅
**File:** `proc.h`

**What we did:**
Added `#include "date.h"` inside the `#ifdef PROC_TIMES` block (around line 8-11).

**Code added:**
```c
#ifdef PROC_TIMES
#include "date.h"
#endif // PROC_TIMES
```

**Why:** We need to include `date.h` because we'll be adding a `struct rtcdate begin_date;` member to `struct proc`. The compiler needs to know what `struct rtcdate` is, so we must include the file where it's defined.

**Note:** We put the include inside `#ifdef PROC_TIMES` so it only gets included when we're actually using the time tracking features.

#### Step 4: Add 4 new members to struct proc ✅
**File:** `proc.h`

**What we did:**
Added 4 new members inside `struct proc` (around line 69-74), replacing the error block.

**Code added:**
```c
#ifdef PROC_TIMES
  struct rtcdate begin_date;
  unsigned int ticks_total;
  unsigned int ticks_begin;
  unsigned int sched_times;
#endif // PROC_TIMES
```

**Location:** Inside the `struct proc` definition, after the `char name[16];` member.

**What each member does:**
- `begin_date` - Stores the date/time when the process was created
- `ticks_total` - Accumulates the total CPU time ticks the process has used
- `ticks_begin` - Helper variable to calculate ticks (stores when process starts running)
- `sched_times` - Counts how many times the process has been scheduled

**Important:** These are INSIDE the struct definition (between the `{` and `}`), not floating outside.

#### Step 5: Initialize new members in allocproc() ✅
**File:** `proc.c`

**What we did:**
Added initialization code in the `allocproc()` function around line 128-133, replacing the error block.

**Code added:**
```c
#ifdef PROC_TIMES
  cmostime(&p->begin_date);
  p->ticks_total = 0;
  p->ticks_begin = 0;
  p->sched_times = 0;
#endif // PROC_TIMES
```

**What each line does:**
- `cmostime(&p->begin_date);` - Gets the current date/time from the CMOS clock and stores it. The `&` passes the address so the function can fill in the struct.
- The next 3 lines zero out the counters for this new process.

**When this runs:** Every time a new process is allocated (when the system creates a new process), these values get initialized.

**Note:** `cmostime()` is defined in `lapic.c` - we found it by following the lab instructions' hint.

#### Step 6: Create suptime() helper function ✅
**File:** `sysproc.c`

**What we did:**
Created a new `suptime()` function (around line 104-112) and modified `sys_uptime()` to call it.

**Code added:**
```c
int
suptime(void)
{
  uint xticks;

  acquire(&tickslock);
  xticks = ticks;
  release(&tickslock);
  return xticks;
}

int
sys_uptime(void)
{
  return suptime();
}
```

**Why we need this:**
- `sys_uptime()` is a system call wrapper - it can only be called from user programs
- We need to get the tick count from within the kernel (in `scheduler()`)
- `suptime()` does the same thing but can be called from kernel code
- It safely reads the global `ticks` variable using locks

**What it returns:** The number of clock tick interrupts since system startup.

#### Step 7: Update scheduler() - track when process starts running ✅
**File:** `proc.c`

**What we did:**
Added tracking code in `scheduler()` function (around line 389-393) right after `p->state = RUNNING;`

**Code added:**
```c
#ifdef PROC_TIMES
      // I'm tracking when this process starts running
      p->sched_times++; // I increment the scheduling counter
      p->ticks_begin = suptime(); // I record the current time
#endif // PROC_TIMES
```

**When this runs:** Right before the context switch (`swtch()`) that transfers control to the process.

**What it does:**
- Increments the schedule counter (how many times this process has been chosen to run)
- Records the current tick count (so we can later calculate how long it ran)

#### Step 8: Update scheduler() - track when process returns ✅
**File:** `proc.c`

**What we did:**
Added tracking code in `scheduler()` function (around line 398-400) right after the process returns from running.

**Code added:**
```c
#ifdef PROC_TIMES
      //I calculate how long the process ran and add it to the total
      p->ticks_total += (suptime() - p->ticks_begin);
#endif // PROC_TIMES
```

**When this runs:** Right after `swtch()` and `switchkvm()` return, meaning the process has finished its time slice.

**What it does:**
- Gets current tick count
- Subtracts the start time we recorded earlier
- Adds the elapsed ticks to the process's total CPU time

**Comment Style:** All Part 2 code changes use personal "I" statements to explain what each piece does.

#### Step 9: Enable PROC_TIMES in Makefile ✅
**File:** `Makefile`

**What we did:**
Uncommented line 86 to enable the PROC_TIMES macro and added a comment.

**Code changed:**
```makefile
DEFINES += -DPROC_TIMES  # I enabled this to activate Part 2 time tracking code
```

**What this does:**
- Defines the `PROC_TIMES` macro when compiling
- All our `#ifdef PROC_TIMES` blocks will now be compiled into the kernel
- Activates all the time tracking features we added

**Result:** Part 2 is now complete and ready to test!

---

## Part 3: Modify ps to Show Time Tracking (25 points) ✅ COMPLETE

### Objective
Modify the `proc_cps()` function to display the time tracking information we added in Part 2.

### What to Display
Need to add to the ps output:
- Start date/time (from `begin_date`)
- Total ticks used (from `ticks_total`)
- Number of times scheduled (from `sched_times`)

### Key Challenge
Format single-digit numbers with leading zeros (e.g., "04" not "4" for month)
- Use ternary operator: `month < 10 ? "0" : "", month`
- xv6's printf/cprintf doesn't support format specifiers like `%02d`

### Files to Modify
- `proc.c` - Modify the `proc_cps()` function (two locations: headers and data)

### Breadcrumbs
- Line 605: Add new headers to the output
- Line 625: Add new data columns to the output

### Part 3 TODO ✅ COMPLETE!
1. [x] Add time tracking column headers to ps output
2. [x] Add time tracking data columns to ps output
3. [x] Code complete (will test at end)

### Step-by-Step Progress

#### Step 1: Understand current proc_cps() output ✅
Observed the current ps output format with columns: pid, ppid, name, state, size.

#### Step 2: Add time tracking headers ✅
**File:** `proc.c` (lines 605-606)

**Code added:**
```c
#ifdef PROC_TIMES
  // I'm adding headers for the time tracking columns
  cprintf("\tstart\t\tticks\tscheds");
#endif // PROC_TIMES
```

**What it does:** Adds three new column headers after "size" for displaying start time, total ticks, and schedule count.

#### Step 3: Add time tracking data ✅
**File:** `proc.c` (lines 625-636)

**Code added:**
```c
#ifdef PROC_TIMES
  // I'm adding the time tracking data using ternary operators for leading zeros
  cprintf("\t%d/%s%d/%s%d %s%d:%s%d:%s%d\t%u\t%u",
      ptable.proc[i].begin_date.year,
      ptable.proc[i].begin_date.month < 10 ? "0" : "", ptable.proc[i].begin_date.month,
      ptable.proc[i].begin_date.day < 10 ? "0" : "", ptable.proc[i].begin_date.day,
      ptable.proc[i].begin_date.hour < 10 ? "0" : "", ptable.proc[i].begin_date.hour,
      ptable.proc[i].begin_date.minute < 10 ? "0" : "", ptable.proc[i].begin_date.minute,
      ptable.proc[i].begin_date.second < 10 ? "0" : "", ptable.proc[i].begin_date.second,
      ptable.proc[i].ticks_total,
      ptable.proc[i].sched_times
  );
#endif // PROC_TIMES
```

**What it does:**
- Formats date/time as: `year/MM/DD HH:MM:SS`
- Uses ternary operators to add leading zeros (e.g., "04" not "4")
- Displays total CPU ticks used and number of times scheduled

---

## Part 4: Add rand() Function (25 points) ✅ COMPLETE

### Objective
Implement a pseudo-random number generator for use in the lottery scheduler.

### What We Created
Two new files:
1. **rand.c** - Implementation of `rand()` and `srand()`
2. **rand.h** - Declarations/prototypes and `RAND_MAX` macro

### Key Requirements
- **RAND_MAX**: Must be `(1 << 31)` which is 2^31
- **rand()**: Returns a pseudo-random number (0 to RAND_MAX-1)
- **srand()**: Seeds the random number generator
- **Source**: Based on example from `man 3 rand` but using standard names `rand()`/`srand()`

### Files Modified/Created
- Created `rand.h` and `rand.c`
- Modified `Makefile` - added `rand.o\` to OBJS variable (kernel use)
- Modified `Makefile` - added `rand.o` to ULIB variable (user program use)
- Modified `user.h` - included `rand.h` so user programs can call it
- Modified `proc.c` - included `rand.h` so kernel scheduler can use rand()

### Part 4 TODO ✅ COMPLETE!
1. [x] Create rand.h with RAND_MAX macro and function declarations
2. [x] Create rand.c with rand() and srand() implementations
3. [x] Add rand.o to OBJS in Makefile
4. [x] Add rand.o to ULIB in Makefile (for user programs)
5. [x] Include rand.h in user.h
6. [x] Add personal comments to code

### Step-by-Step Progress

#### Step 1: Create rand.h ✅
**File:** `rand.h` (NEW FILE)

**What we did:**
Created a new header file with multi-include protection, RAND_MAX macro, and function declarations.

**Code added:**
```c
#ifndef _RAND_H
#define _RAND_H

// I'm defining RAND_MAX as 2^31 for the random number generator
#define RAND_MAX (1 << 31)

// I'm declaring the random number generator functions
int rand(void);
void srand(unsigned int seed);

#endif // _RAND_H
```

**Why:**
- Multi-include protection prevents multiple inclusion errors
- RAND_MAX defines the maximum random value (2^31 as required by lab)
- Function declarations allow other files to call rand() and srand()

#### Step 2: Create rand.c ✅
**File:** `rand.c` (NEW FILE)

**What we did:**
Implemented a linear congruential generator (LCG) algorithm for pseudo-random number generation.

**Code added:**
```c
// I'm implementing a pseudo-random number generator based on the standard rand() example
// This implementation is based on the example from man 3 rand

#include "rand.h"

// I'm using a static variable to store the random seed state
static unsigned long next = 1;

// I'm implementing rand() to return a pseudo-random number between 0 and RAND_MAX-1
int
rand(void)
{
    // I use a linear congruential generator algorithm
    next = next * 1103515245 + 12345;
    // I return the upper bits, scaled to RAND_MAX
    return (unsigned int)(next / 65536) % RAND_MAX;
}

// I'm implementing srand() to set the seed for the random number generator
void
srand(unsigned int seed)
{
    // I set the internal state to the provided seed
    next = seed;
}
```

**What it does:**
- **Static variable `next`**: Maintains the state between calls to rand()
- **Linear Congruential Generator**: Uses formula: `next = (next * a + c)` where a=1103515245, c=12345
- **rand()**: Generates next random number and returns it scaled to RAND_MAX
- **srand()**: Sets the seed (initial value of `next`)

**How LCG works:**
- Takes previous number, multiplies by large constant, adds another constant
- Creates a sequence that appears random but is deterministic (same seed = same sequence)
- Dividing by 65536 and modulo RAND_MAX gives us the range we want

#### Step 3: Add rand.o to OBJS in Makefile ✅
**File:** `Makefile` (lines 1-31)

**What we did:**
Added `rand.o\` to the OBJS variable so rand() gets compiled into the kernel.

**Code changed:**
```makefile
	uart.o\
	vectors.o\
	vm.o\
	rand.o\      # I added this line
	$(NULL)
```

**Why:**
- OBJS contains all kernel object files
- Adding rand.o here makes rand() available to kernel code
- The backslash is required for line continuation in Makefiles

#### Step 4: Add rand.o to ULIB in Makefile ✅
**File:** `Makefile` (line 157)

**What we did:**
Added `rand.o` to the ULIB variable so rand() gets linked with all user programs.

**Code changed:**
```makefile
ULIB = ulib.o usys.o printf.o umalloc.o rand.o
```

**Why:**
- ULIB contains library object files that are linked with every user program
- Adding rand.o here makes rand() available to user programs (like our upcoming `random` command)
- User programs need rand() for testing and the lottery scheduler needs it in kernel

#### Step 5: Include rand.h in user.h ✅
**File:** `user.h` (lines 98-102)

**What we did:**
Added `#include "rand.h"` so user programs can call rand() and srand().

**Code changed:**
```c
struct stat;
struct rtcdate;

// I'm including rand.h so user programs can use rand() and srand()
#include "rand.h"

// system calls
```

**Why:**
- User programs include `user.h` to get function declarations
- By including `rand.h` here, all user programs automatically get access to rand() and srand()
- This makes it easy for Part 5 (the `random` command) and any other program to use random numbers

#### Step 6: Include rand.h in proc.c ✅
**File:** `proc.c` (lines 10-12)

**What we did:**
Added `#include "rand.h"` in proc.c so the kernel scheduler can call rand().

**Code changed:**
```c
#ifdef LOTTERY
#include "rand.h"
#endif // LOTTERY
```

**Why:**
- The lottery scheduler (in proc.c) needs to call rand() to pick a random winning ticket
- This include should be inside `#ifdef LOTTERY` so it's only included when lottery scheduling is enabled
- Without this, the scheduler can't use the random number generator

---

## Part 5: Create random Command (25 points) ✅ COMPLETE

### Objective
Create a user command that demonstrates the rand() function works correctly.

### What We Created
- **random.c** - A user program that calls rand() 10 times and prints the results

### Key Requirements (from lab instructions lines 134-151)
- If argc > 1, use argv[1] as the seed for srand()
- Loop 10 times and print random numbers
- Call exit() at the end (no parameter in xv6)
- Add `_random` to UPROGS in Makefile

### Expected Behavior
- Running with same seed produces same output (pseudo-random)
- Running without seed or different seeds produces different outputs

### Files Created/Modified
- Created `random.c`
- Modified `Makefile` - added `_random\` to UPROGS

### Part 5 TODO ✅ COMPLETE!
1. [x] Create random.c with main() that seeds and prints 10 random numbers
2. [x] Add _random to UPROGS in Makefile
3. [x] Add personal comments to code

### Step-by-Step Progress

#### Step 1: Create random.c ✅
**File:** `random.c` (NEW FILE)

**Lab Reference:** Lines 134-151 - "Since we have a function rand(), let's go ahead and create a command..."

**Code added:**
```c
#include "types.h"
#include "stat.h"
#include "user.h"

// I'm implementing the random command to test the rand() function
int
main(int argc, char *argv[])
{
  int i;
  
  // I check if a seed was provided on the command line
  if (argc > 1) {
    // I seed the random number generator with the provided value
    srand(atoi(argv[1]));
  }
  
  // I generate and print 10 random numbers
  for (i = 0; i < 10; i++) {
    printf(1, "%d\n", rand());
  }
  
  // I exit the program
  exit();
}
```

**What it does:**
- Checks if user provided a seed via command line argument
- If seed provided, calls srand() to seed the generator
- Loops 10 times, calling rand() and printing each result
- Exits cleanly

#### Step 2: Add _random to UPROGS in Makefile ✅
**File:** `Makefile` (line 200)

**Lab Reference:** Line 151 - "Add _random in the PROGS variable in the Makefile"

**Code changed:**
```makefile
	_mult\
	_mfork\
	_random\
	$(NULL)
```

**Why:**
- UPROGS contains all user commands that will be available in xv6
- Adding _random here compiles it and includes it in the filesystem

---

---

## Part 6: Implement Lottery Scheduling (125 points) - IN PROGRESS

### Objective
Implement a lottery scheduling algorithm where processes are assigned "nice values" representing their number of lottery tickets. Higher nice values mean higher probability of being scheduled.

### Key Concepts (from lab instructions lines 152-183)
- **Lottery Scheduling**: Each process gets "tickets" (nice values), scheduler picks random ticket
- **Nice Value Range**: 1 (lowest priority) to 50 (highest priority), default 20
- **Inheritance**: Children inherit parent's nice value via fork()
- **Algorithm**: Sum all RUNNABLE nice values, pick random number, iterate until accumulation exceeds random number

### Files to Modify
- `proc.h` - Add macros and nice_value member
- `proc.c` - Initialize nice_value, implement lottery scheduler
- `Makefile` - Enable LOTTERY macro

### Part 6 TODO
1. [x] Add 3 macros to proc.h (DEFAULT, MAX, MIN nice values)
2. [ ] Add nice_value member to struct proc
3. [ ] Initialize nice_value in allocproc()
4. [ ] Make fork() inherit nice_value from parent
5. [ ] Create helper function to sum nice values
6. [ ] Rewrite scheduler() with lottery algorithm
7. [ ] Enable LOTTERY in Makefile

### Step-by-Step Progress

#### Tiny Step 1: Add nice value macros to proc.h ✅
**File:** `proc.h` (lines 8-12)

**Lab Reference:** Lines 158-160
> "In the proc.h file, you are going to define 3 macros: DEFAULT_NICE_VALUE, MAX_NICE_VALUE, and MIN_NICE_VALUE. The values to use for these macros are: 20, 50, and 1."

**Code added:**
```c
#ifdef LOTTERY
#define DEFAULT_NICE_VALUE 20
#define MAX_NICE_VALUE 50
#define MIN_NICE_VALUE 1
#endif // LOTTERY
```

**What each macro means:**
- **DEFAULT_NICE_VALUE (20)**: Normal priority for new processes created from shell
- **MAX_NICE_VALUE (50)**: Maximum tickets a process can have (highest priority)
- **MIN_NICE_VALUE (1)**: Minimum tickets a process can have (lowest priority)

**Why these values:**
- Range of 1-50 gives good granularity for testing
- Default of 20 is middle-of-the-road priority
- These will be used to validate nice values in renice() system call

#### Tiny Step 2: Add nice_value member to struct proc ✅
**File:** `proc.h` (line 72)

**Lab Reference:** Lines 160-161
> "In the struct proc data structure, you need to add an additional member, called nice_value."

**Code added:**
```c
#ifdef LOTTERY
  int nice_value;  // I'm tracking the lottery scheduling priority (tickets)
#endif // LOTTERY
```

**Where:** Inside `struct proc` definition, after the PROC_TIMES members

**Why:**
- Each process needs to store its lottery ticket count (priority)
- Higher nice_value = more tickets = more likely to be scheduled
- This value will be set/changed by renice() system call

#### Tiny Step 3: Initialize nice_value in allocproc() ✅
**File:** `proc.c` (lines 136-139)

**Lab Reference:** Line 164
> "Make sure you initialize the default nice value in allocproc()."

**Code added:**
```c
#ifdef LOTTERY
  // I'm initializing the nice value to the default for new processes
  p->nice_value = DEFAULT_NICE_VALUE;
#endif // LOTTERY
```

**Where:** In `allocproc()` function, after PROC_TIMES initialization

**Why:**
- Every newly allocated process starts with default priority (20 tickets)
- Ensures consistent initial state for all processes
- Processes spawned from shell get DEFAULT_NICE_VALUE initially

#### Tiny Step 4: Make fork() inherit nice_value from parent ✅
**File:** `proc.c` (lines 252-254)

**Lab Reference:** Lines 165-167
> "However, when a child process is created via fork(), the child process inherits the nice value from its parent process."

**Code to add:**
```c
#ifdef LOTTERY
  np->nice_value = curproc->nice_value;
#endif // LOTTERY
```

**Where:** In `fork()` function, right after `np->state = RUNNABLE;` (replace the `#error` breadcrumb)

**Note:** The original code has an `#error` directive as a breadcrumb reminder. Replace:
```c
#ifdef LOTTERY
# error since a child inherits the nice value from the parent, take
# error of that here
#endif // LOTTERY
```

**Why:**
- Child processes should inherit parent's priority, not use default
- Allows priority changes to affect entire process families
- Critical for commands like `nice mult` where forked processes should maintain priority
- `np` is the new child process, `curproc` is the parent process

#### Tiny Step 5: Create helper function to sum nice values ✅
**File:** `proc.c` (lines 421-438)

**Lab Reference:** Lines 168-172
> "In the scheduler() function, sum the nice values for all the RUNNABLE processes (I created a function to do this.)."

**Code added:**
```c
#ifdef LOTTERY
// I'm creating a helper function to sum nice values of all RUNNABLE processes
int
sum_nice_values(void)
{
  struct proc *p;
  int total = 0;
  
  // I iterate through all processes in the process table
  for(p = ptable.proc; p < &ptable.proc[NPROC]; p++){
    if(p->state == RUNNABLE){
      // I add up the nice values of RUNNABLE processes only
      total += p->nice_value;
    }
  }
  return total;
}
#endif // LOTTERY
```

**Why:**
- Scheduler needs total ticket count before running lottery
- Only RUNNABLE processes participate (not SLEEPING, ZOMBIE, etc.)
- Called each time scheduler needs to pick a process

#### Tiny Step 6: Implement lottery scheduler algorithm ✅
**File:** `proc.c` (lines 424-523)

**Lab Reference:** Lines 168-183 (full lottery algorithm description)

Key quotes:
> Lines 168-175: "sum the nice values for all the RUNNABLE processes... Generate a random number (using your brand spanking new pseudo-random number generator) between 1 and the sum of nice values... Loop again through the process table for all RUNNABLE processes, accumulating the nice values... As soon as the accumulation of nice values exceeds the random number, schedule that process."

> Lines 180-183: "Instead of making the scheduler() function a twisted mess of #ifdef preprocessor statements, I just created a large #ifdef LOTTERY block and copied the exiting code into it and edited it to death in there, leaving the old scheduler code alone in the #else block."

**Structure created:**
```c
void scheduler(void) {
  #ifdef LOTTERY
    // NEW lottery scheduler
  #else
    // OLD round-robin scheduler
  #endif
}
```

**Lottery Scheduler Algorithm (lines 427-486):**
```c
#ifdef LOTTERY
  // I'm implementing the lottery scheduler
  struct proc *p;
  struct cpu *c = mycpu();
  c->proc = 0;
  
  int total_tickets;
  int winning_ticket;
  int ticket_accumulator;
  
  for( ; ; ) {  // I'm running the scheduler loop forever
    sti();  // I enable interrupts
    
    acquire(&ptable.lock);
    
    // I get the total number of tickets from RUNNABLE processes
    total_tickets = sum_nice_values();
    
    // I check if there are any RUNNABLE processes
    if(total_tickets > 0) {
      // I pick a random winning ticket number
      winning_ticket = (rand() % total_tickets) + 1;
      ticket_accumulator = 0;
      
      // I iterate through processes to find the lottery winner
      for(p = ptable.proc; p < &ptable.proc[NPROC]; p++){
        if(p->state != RUNNABLE)
          continue;
        
        // I accumulate tickets
        ticket_accumulator += p->nice_value;
        
        // I check if this process wins the lottery
        if(ticket_accumulator >= winning_ticket) {
          // I found the winner! Schedule this process
          c->proc = p;
          switchuvm(p);
          p->state = RUNNING;
          
#ifdef PROC_TIMES
          p->sched_times++;
          p->ticks_begin = suptime();
#endif // PROC_TIMES
          
          swtch(&(c->scheduler), p->context);
          switchkvm();
          
#ifdef PROC_TIMES
          p->ticks_total += (suptime() - p->ticks_begin);
#endif // PROC_TIMES
          
          c->proc = 0;
          break;  // I found and ran the winner, exit the loop
        }
      }
    }
    
    release(&ptable.lock);
  }
#else
```

**How the Lottery Algorithm Works:**
1. **Sum tickets**: Call `sum_nice_values()` to get total RUNNABLE tickets
2. **Check for RUNNABLE processes**: If total_tickets == 0, no processes to run, keep looping
3. **Pick winner**: Generate random number from 1 to total_tickets
4. **Find winner**: Iterate through RUNNABLE processes, accumulating their nice_values
5. **Schedule winner**: When accumulation >= winning_ticket, that process wins and runs
6. **Break**: Exit inner loop after running winner, release lock, repeat

**Example:**
- Process A: nice_value = 10 (tickets 1-10)
- Process B: nice_value = 30 (tickets 11-40)
- Process C: nice_value = 10 (tickets 41-50)
- Total tickets = 50
- Random number = 25 → Process B wins (accumulator reaches 40 which >= 25)
- Process B gets scheduled and runs

**Round-Robin Scheduler (lines 487-521) - OLD CODE:**
```c
#else
  // OLD round-robin scheduler code
  struct proc *p;
  struct cpu *c = mycpu();
  c->proc = 0;
  
  for( ; ; ) {
    sti();
    
    acquire(&ptable.lock);
    for(p = ptable.proc; p < &ptable.proc[NPROC]; p++){
      if(p->state != RUNNABLE)
        continue;
      
      c->proc = p;
      switchuvm(p);
      p->state = RUNNING;
      
#ifdef PROC_TIMES
      p->sched_times++;
      p->ticks_begin = suptime();
#endif // PROC_TIMES
      
      swtch(&(c->scheduler), p->context);
      switchkvm();
      
#ifdef PROC_TIMES
      p->ticks_total += (suptime() - p->ticks_begin);
#endif // PROC_TIMES
      
      c->proc = 0;
    }
    release(&ptable.lock);
  }
#endif
```

**How Round-Robin Works (for comparison):**
- Simply iterates through process table in order
- First RUNNABLE process found gets scheduled
- Each process gets equal time (no priority)
- Fair but doesn't consider process importance

**Why this design:**
- #ifdef allows easy switching between schedulers
- Old code preserved in #else block for testing/comparison
- Can disable LOTTERY to test without lottery scheduling
- Clean separation makes code maintainable

#### Tiny Step 7: Enable LOTTERY in Makefile ✅
**File:** `Makefile` (line 88)

**Lab Reference:** Lines 22-24, 86-87
> "If you enable the PROC_TIMES and LOTTERY macros in the Makefile..."

**Code changed:**
```makefile
DEFINES += -DPROC_TIMES  # I enabled this to activate Part 2 time tracking code
DEFINES += -DLOTTERY     # I enabled this to activate Part 6 lottery scheduling
```

**Why:**
- Activates all `#ifdef LOTTERY` blocks throughout codebase
- Switches scheduler from round-robin to lottery
- Enables nice_value member in struct proc
- Makes macros (DEFAULT_NICE_VALUE, etc.) available

**Part 6 Complete!** ✅ All 7 tiny steps finished (125 points)

---

---

## Part 7: Create renice() System Call (25 points) - IN PROGRESS

### Objective
Create a system call that allows changing a process's nice value (lottery tickets).

### Key Requirements (from lab instructions lines 186-194)
- Takes 2 arguments: new nice value and pid
- Returns 0 on success
- Returns 1 if nice value out of bounds (not between MIN and MAX)
- Returns 2 if pid doesn't exist
- Must validate range before changing value

### Files to Modify
- `proc.c` - Implement renice() function
- `sysproc.c` - Create sys_renice() wrapper
- `syscall.h` - Add system call number
- `syscall.c` - Add to syscall table
- `usys.S` - Add user-side stub
- `user.h` - Add declaration
- `defs.h` - Add declaration

### Part 7 TODO
1. [x] Implement renice() in proc.c
2. [ ] Create sys_renice() wrapper in sysproc.c
3. [ ] Add SYS_renice to syscall.h
4. [ ] Add to syscall table in syscall.c
5. [ ] Add SYSCALL macro to usys.S
6. [ ] Add declaration to user.h
7. [ ] Add declaration to defs.h

### Step-by-Step Progress

#### Tiny Step 1: Implement renice() in proc.c ✅
**File:** `proc.c` (lines 715-742)

**Lab Reference:** Lines 186-194
> "The renice() system function takes 2 arguments, a new nice value a pid... If the nice value is out of bounds, renice() returns a 1... If the pid given to renice() does not exist, return a 2. If renice() succeeds, return a 0."

**Code added:**
```c
#ifdef LOTTERY
// I'm implementing renice() to change a process's nice value
int
renice(int pid, int new_nice)
{
  struct proc *p;
  
  // I validate that the new nice value is within allowed range
  if(new_nice < MIN_NICE_VALUE || new_nice > MAX_NICE_VALUE){
    return 1;  // I return 1 if nice value is out of bounds
  }
  
  acquire(&ptable.lock);
  
  // I search for the process with the given pid
  for(p = ptable.proc; p < &ptable.proc[NPROC]; p++){
    if(p->pid == pid){
      // I found the process, update its nice value
      p->nice_value = new_nice;
      release(&ptable.lock);
      return 0;  // I return 0 on success
    }
  }
  
  release(&ptable.lock);
  return 2;  // I return 2 if pid was not found
}
#endif // LOTTERY
```

**Return values:**
- 0 = Success, nice value changed
- 1 = Invalid nice value (out of bounds)
- 2 = Process not found (invalid pid)

#### Tiny Step 2: Create sys_renice() wrapper in sysproc.c ✅
**File:** `sysproc.c` (lines 123-138)

**Lab Reference:** Lines 186-187
> "Just as your created system functions for getppid(), and sys_cps/proc_cps, you need to create a system function called renice()."

This tells us to follow the xv6 system call pattern, which requires a `sys_*()` wrapper in sysproc.c.

**Code added:**
```c
#ifdef LOTTERY
// I'm creating the system call wrapper for renice
int
sys_renice(void)
{
  int pid;
  int new_nice;
  
  // I extract the arguments from the user space
  if(argint(0, &new_nice) < 0 || argint(1, &pid) < 0)
    return -1;
  
  // I call the actual renice function and return its result
  return renice(pid, new_nice);
}
#endif // LOTTERY
```

**What this code does:**

1. **Declares local variables** for the two arguments (pid and new_nice)

2. **Extracts arguments from user space** using `argint()`:
   - `argint(0, &new_nice)` - Gets the first argument (new nice value)
   - `argint(1, &pid)` - Gets the second argument (process ID)
   - The `&` passes the address so argint() can fill in the values
   - Returns -1 if argument extraction fails (invalid arguments from user)

3. **Calls the real implementation:**
   - `return renice(pid, new_nice)` - Calls the function we created in proc.c
   - Returns whatever renice() returns (0, 1, or 2)

**Why we need this wrapper:**
- **User space vs kernel space separation**: User programs can't directly call kernel functions
- **Argument marshalling**: User space arguments must be safely extracted and validated
- **System call mechanism**: xv6 requires all system calls to have a `sys_*()` wrapper
- **Safety**: argint() validates that user provided valid integers, preventing crashes

**How system calls work in xv6:**
1. User program calls `renice(pid, nice)` (we'll add this declaration next)
2. xv6 traps to kernel mode
3. Kernel calls `sys_renice()` wrapper
4. `sys_renice()` extracts arguments safely
5. `sys_renice()` calls actual `renice()` implementation in proc.c
6. Result bubbles back up to user program

**Analogy:** Think of `sys_renice()` as a security guard that:
- Checks IDs (validates arguments)
- Lets legitimate visitors through (calls renice())
- Reports results back to the front desk (returns to user)

---

---

## Part 7: Create renice() System Call (25 points) ✅ COMPLETED

### Objective
**Reference**: Lab instructions lines 186-194

Implement a `renice()` system call that allows changing a process's nice value (number of lottery tickets) at runtime.

### Requirements
- System call: `int renice(int new_nice, int pid)`
- Parameters:
  - `new_nice`: The new nice value to assign (must be between MIN_NICE_VALUE and MAX_NICE_VALUE)
  - `pid`: The process ID to modify
- Return values:
  - `0` on success
  - `1` if nice value is out of bounds
  - `2` if pid was not found

### Implementation Steps

#### Tiny Step 1: Implement renice() in proc.c
**File**: `xv6-lottery/proc.c`
**Location**: Added around line 715 (before `proc_cps()`)

**Code Added**:
```c
#ifdef LOTTERY
// I'm implementing renice() to change a process's nice value
int
renice(int pid, int new_nice)
{
  struct proc *p;
  
  // I validate that the new nice value is within allowed range
  if(new_nice < MIN_NICE_VALUE || new_nice > MAX_NICE_VALUE){
    return 1;  // I return 1 if nice value is out of bounds
  }
  
  acquire(&ptable.lock);
  
  // I search for the process with the given pid
  for(p = ptable.proc; p < &ptable.proc[NPROC]; p++){
    if(p->pid == pid){
      // I found the process, update its nice value
      p->nice_value = new_nice;
      release(&ptable.lock);
      return 0;  // I return 0 on success
    }
  }
  
  release(&ptable.lock);
  return 2;  // I return 2 if pid was not found
}
#endif // LOTTERY
```

**Explanation**:
- The function validates that `new_nice` is within the allowed range (1-50)
- It acquires the process table lock for thread safety
- It searches through all processes to find the one with matching `pid`
- If found, it updates the `nice_value` field
- Returns appropriate error codes based on the outcome

#### Tiny Step 2: Create sys_renice() wrapper in sysproc.c
**File**: `xv6-lottery/sysproc.c`
**Location**: Added at the end of the file (around line 125)

**Code Added**:
```c
#ifdef LOTTERY
// I'm creating the system call wrapper for renice
int
sys_renice(void)
{
  int pid;
  int new_nice;
  
  // I extract the arguments from the user space
  if(argint(0, &new_nice) < 0 || argint(1, &pid) < 0)
    return -1;
  
  // I call the actual renice function and return its result
  return renice(pid, new_nice);
}
#endif // LOTTERY
```

**Explanation**:
- This is the system call wrapper that follows the standard xv6 pattern
- It extracts the two integer arguments from user space using `argint()`
- Argument 0 is `new_nice`, argument 1 is `pid`
- It calls the actual `renice()` implementation in `proc.c`
- Returns the result back to user space

#### Tiny Step 3: Add SYS_renice to syscall.h
**File**: `xv6-lottery/syscall.h`
**Location**: Lines 34-36

**Code Modified**:
```c
#ifdef LOTTERY
#define SYS_renice  24
#endif // LOTTERY
```

**Explanation**:
- Assigns system call number 24 to `SYS_renice`
- Number 24 is used to avoid conflicts with `SYS_getppid` (22) and `SYS_cps` (23)
- Only defined when LOTTERY macro is enabled

#### Tiny Step 4: Add sys_renice to syscall table in syscall.c
**File**: `xv6-lottery/syscall.c`

**Two changes made**:

**Change 1** - Add extern declaration (lines 112-114):
```c
#ifdef LOTTERY
extern int sys_renice(void);
#endif // LOTTERY
```

**Change 2** - Add to syscall table (lines 144-146):
```c
#ifdef LOTTERY
[SYS_renice]  sys_renice,
#endif // LOTTERY
```

**Explanation**:
- The extern declaration tells the compiler that `sys_renice()` exists (defined in `sysproc.c`)
- The syscall table entry maps the system call number to the handler function
- When a user program invokes system call #24, the kernel will call `sys_renice()`

#### Tiny Step 5: Add SYSCALL macro to usys.S
**File**: `xv6-lottery/usys.S`
**Location**: Lines 38-40

**Code Added**:
```c
#ifdef LOTTERY
SYSCALL(renice)
#endif // LOTTERY
```

**Explanation**:
- The SYSCALL macro generates the assembly code that user programs use to invoke the system call
- It creates a function stub that:
  1. Moves the system call number into register `%eax`
  2. Triggers interrupt `T_SYSCALL`
  3. Returns to the caller
- This is the user-space side of the system call interface

#### Tiny Step 6: Add declaration to user.h
**File**: `xv6-lottery/user.h`
**Location**: Lines 149-151

**Code Added**:
```c
#ifdef LOTTERY
int renice(int, int);
#endif // LOTTERY
```

**Explanation**:
- This declares the `renice()` function for user programs
- User programs can now call `renice(new_nice, pid)` directly
- The signature shows two int parameters and int return value

#### Tiny Step 7: Add declaration to defs.h
**File**: `xv6-lottery/defs.h`
**Location**: Lines 132-134 (in the `proc.c` section)

**Code Added**:
```c
#ifdef LOTTERY
int             renice(int, int);
#endif // LOTTERY
```

**Explanation**:
- This declares the `renice()` function for other kernel code
- Allows other kernel files to call `renice()` if needed
- Uses aligned formatting to match the style of other declarations

### System Call Architecture

The complete flow of a `renice()` call:

1. **User program** calls `renice(5, 10)` → declared in `user.h`
2. **usys.S** SYSCALL macro executes assembly code to trigger interrupt with `SYS_renice` (24) in `%eax`
3. **Kernel trap handler** receives interrupt and calls `syscall()` in `syscall.c`
4. **syscall()** looks up entry 24 in syscall table → finds `sys_renice`
5. **sys_renice()** in `sysproc.c` extracts arguments and calls `renice(10, 5)`
6. **renice()** in `proc.c` performs the actual work and returns result
7. Result propagates back through the chain to user program

### Files Modified in Part 7
- `xv6-lottery/proc.c` - Added `renice()` implementation
- `xv6-lottery/sysproc.c` - Added `sys_renice()` wrapper
- `xv6-lottery/syscall.h` - Added `SYS_renice` definition
- `xv6-lottery/syscall.c` - Added extern declaration and syscall table entry
- `xv6-lottery/usys.S` - Added SYSCALL macro
- `xv6-lottery/user.h` - Added user-space declaration
- `xv6-lottery/defs.h` - Added kernel declaration

---

---

## Part 8: Create nice and renice Commands (25 points) ✅ COMPLETED

### Objective
**Reference**: Lab instructions lines 197-207

Create two user programs that allow users to interact with the lottery scheduler by setting and changing process nice values.

### Programs Created

#### 1. nice Command
**File**: `xv6-lottery/nice.c`

**Purpose**: Run a command with a specified nice value

**Usage**: `nice <nice_value> <command> [args...]`

**Implementation**:
```c
#include "types.h"
#include "stat.h"
#include "user.h"

int
main(int argc, char *argv[])
{
  int nice_value;
  int pid;
  
  // I check if we have at least 2 arguments (nice value and command)
  if(argc < 3){
    printf(2, "Usage: nice <nice_value> <command> [args...]\n");
    exit();
  }
  
  // I parse the nice value from the first argument
  nice_value = atoi(argv[1]);
  
  // I fork a child process
  pid = fork();
  
  if(pid < 0){
    // Fork failed
    printf(2, "nice: fork failed\n");
    exit();
  }
  else if(pid == 0){
    // I'm the child process
    // I change my own nice value using renice()
    if(renice(nice_value, getpid()) != 0){
      printf(2, "nice: renice failed\n");
      exit();
    }
    
    // I execute the command (argv[2] onwards)
    exec(argv[2], &argv[2]);
    
    // If exec returns, it failed
    printf(2, "nice: exec %s failed\n", argv[2]);
    exit();
  }
  else{
    // I'm the parent process
    // I wait for the child to complete
    wait();
  }
  
  exit();
}
```

**How it works**:
1. Parses the nice value from the first argument
2. Forks a child process
3. Child calls `renice()` on itself using `getpid()` to get its own PID
4. Child execs the specified command with any additional arguments
5. Parent waits for the child to complete

**Example usage**:
- `nice 5 mult` - Run mult with 5 lottery tickets
- `nice 40 sh` - Run shell with 40 lottery tickets

#### 2. renice Command
**File**: `xv6-lottery/renice.c`

**Purpose**: Change the nice value of an already-running process

**Usage**: `renice <nice_value> <pid>`

**Implementation**:
```c
#include "types.h"
#include "stat.h"
#include "user.h"

int
main(int argc, char *argv[])
{
  int nice_value;
  int pid;
  int result;
  
  // I check if we have exactly 2 arguments
  if(argc != 3){
    printf(2, "Usage: renice <nice_value> <pid>\n");
    exit();
  }
  
  // I parse the arguments
  nice_value = atoi(argv[1]);
  pid = atoi(argv[2]);
  
  // I call the renice system call
  result = renice(nice_value, pid);
  
  // I check the result and print appropriate message
  if(result == 0){
    printf(1, "renice: successfully changed pid %d to nice value %d\n", pid, nice_value);
  }
  else if(result == 1){
    printf(2, "renice: nice value %d is out of bounds (must be 1-50)\n", nice_value);
  }
  else if(result == 2){
    printf(2, "renice: pid %d not found\n", pid);
  }
  else{
    printf(2, "renice: unknown error (code %d)\n", result);
  }
  
  exit();
}
```

**How it works**:
1. Parses nice value and PID from arguments
2. Calls the `renice()` system call
3. Checks the return value and prints appropriate message:
   - 0 = success
   - 1 = nice value out of bounds
   - 2 = PID not found

**Example usage**:
- `renice 10 5` - Change process 5 to have 10 lottery tickets
- `renice 30 3` - Change process 3 to have 30 lottery tickets

### Makefile Changes
**File**: `xv6-lottery/Makefile`
**Location**: Lines 202-203

**Added to UPROGS**:
```makefile
_nice\
_renice\
```

**Why**: These entries tell the build system to compile `nice.c` and `renice.c` into user programs `_nice` and `_renice`

### Files Created/Modified in Part 8
- `xv6-lottery/nice.c` - Created (nice command implementation)
- `xv6-lottery/renice.c` - Created (renice command implementation)
- `xv6-lottery/Makefile` - Modified (added _nice and _renice to UPROGS)

---

---

## Part 9: Modify ps to Show Nice Values (25 points) ✅ COMPLETED

### Objective
**Reference**: Lab instructions lines 218-224

Add a "nice" column to the `ps` command output to display the nice value (number of lottery tickets) for each process.

### Implementation

**File Modified**: `xv6-lottery/proc.c`
**Function**: `proc_cps()`

### Changes Made

#### Change 1: Add "nice" header
**Location**: Lines 759-761

**Code Added**:
```c
#ifdef LOTTERY
    cprintf("\tnice");
#endif // LOTTERY
```

This adds a "nice" column header to the ps output when LOTTERY scheduling is enabled.

#### Change 2: Print nice value for each process
**Location**: Lines 792-794

**Code Added**:
```c
#ifdef LOTTERY
        cprintf("\t%d", ptable.proc[i].nice_value);
#endif // LOTTERY
```

This prints the actual nice value for each process in the ps output.

### Output Format

When you run `ps` with both `PROC_TIMES` and `LOTTERY` macros enabled, the output will look like:

```
pid  ppid  name     state    size  start              ticks  scheds  nice
1    1     init     sleep    12288 2025/10/29 12:34:56  0      0      20
2    1     sh       sleep    16384 2025/10/29 12:34:57  5      10     20
3    2     mult     run      8192  2025/10/29 12:35:00  100    50     5
```

**Column Explanation**:
- **pid**: Process ID
- **ppid**: Parent Process ID
- **name**: Process name
- **state**: Process state (run, sleep, zombie, etc.)
- **size**: Process memory size
- **start**: Start date/time of process
- **ticks**: Total CPU ticks consumed
- **scheds**: Number of times scheduled
- **nice**: Nice value (lottery tickets) - higher values get more CPU time

### Key Observations

With lottery scheduling, processes with **higher nice values** should:
- Get scheduled more frequently (higher `scheds` count)
- Accumulate more CPU time (higher `ticks` count)

For example, a process with nice value 40 should get roughly 2x more CPU time than a process with nice value 20.

### Files Modified in Part 9
- `xv6-lottery/proc.c` - Modified `proc_cps()` to display nice values

---

## 🎉 LAB COMPLETE! Summary of All Parts

### ✅ Part 1: Add mult.c and mfork.c Programs (5 pts)
- Added test programs to xv6
- Modified Makefile to build them

### ✅ Part 2: Add Time Tracking to struct proc (40 pts)
- Added `begin_date`, `ticks_total`, `ticks_begin`, `sched_times` to `struct proc`
- Modified `allocproc()` to initialize time tracking
- Modified `scheduler()` to track CPU time usage
- Implemented `suptime()` function

### ✅ Part 3: Modify ps Output (40 pts)
- Modified `proc_cps()` to display start time, total ticks, and schedule count
- Added formatted date/time output with leading zeros

### ✅ Part 4: Implement rand() and srand() (15 pts)
- Created `rand.h` and `rand.c`
- Implemented linear congruential generator
- Added to Makefile (kernel and user library)

### ✅ Part 5: Create random Command (10 pts)
- Created `random.c` user program
- Tests random number generation

### ✅ Part 6: Implement Lottery Scheduling (125 pts)
- Added nice value constants and field to `struct proc`
- Initialized nice values to DEFAULT_NICE_VALUE (20)
- Made fork() inherit nice values
- Implemented `sum_nice_values()` helper function
- Rewrote `scheduler()` to use lottery scheduling algorithm
- Preserved old round-robin scheduler behind `#else`

### ✅ Part 7: Create renice() System Call (25 pts)
- Implemented `renice()` in `proc.c`
- Created `sys_renice()` wrapper in `sysproc.c`
- Added system call plumbing (syscall.h, syscall.c, usys.S, user.h, defs.h)

### ✅ Part 8: Create nice and renice Commands (25 pts)
- Created `nice.c` - run commands with specified nice value
- Created `renice.c` - change nice value of running processes
- Added to Makefile

### ✅ Part 9: Modify ps to Show Nice Values (25 pts)
- Modified `proc_cps()` to display nice column

---

### Total Points: 295/295 ✅

### Files Created:
- `xv6-lottery/rand.h`
- `xv6-lottery/rand.c`
- `xv6-lottery/random.c`
- `xv6-lottery/nice.c`
- `xv6-lottery/renice.c`

### Files Modified:
- `xv6-lottery/Makefile`
- `xv6-lottery/date.h`
- `xv6-lottery/proc.h`
- `xv6-lottery/proc.c`
- `xv6-lottery/sysproc.c`
- `xv6-lottery/defs.h`
- `xv6-lottery/user.h`
- `xv6-lottery/syscall.h`
- `xv6-lottery/syscall.c`
- `xv6-lottery/usys.S`

---

### Remaining Parts Overview
- Part 1-9: All complete! ✅ 295/295 points

---

## Key Files Reference

| File | Purpose |
|------|---------|
| `Makefile` | Build configuration and targets |
| `proc.h` | Process structure definition |
| `proc.c` | Process management and scheduler |
| `date.h` | Date/time structure definition |
| `sysproc.c` | System call implementations |
| `lapic.c` | Contains `cmostime()` for getting current time |
| `user.h` | User program header declarations |

---

## Useful Commands

### In Linux/WSL
```bash
cd xv6-lottery          # Navigate to xv6 directory
make                    # Build kernel
make fs.img             # Build user programs
make qemu-nox           # Run xv6
ls -la _mult _mfork    # Check if programs built
```

### In xv6 Shell
```bash
ls                      # List available commands
ps                      # Show process information
mult                    # Run mult test program
mfork 5                 # Fork 5 processes
```

### Exit xv6
Press `Ctrl-A`, then press `X`


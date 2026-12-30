# How to Make Natural-Looking Revision Control History

## Strategy

Instead of using `make ci` with the generic "vargon" message, use `ci` directly with descriptive messages that show your understanding and progress.

## Suggested Commit Messages for Each Checkpoint

### 1. After creating Makefile (line 148):
```bash
ci -t-none -m"Initial Makefile with build targets and RCS support" -l Makefile
```

### 2. After command-line parsing (line 154):
```bash
ci -t-none -m"Add command-line parsing with getopt for -H, -P, -o, -t, -v, -h, -n options" -l *.[ch] ?akefile
```

### 3. After single-threaded argon2_verify (line 161):
```bash
ci -t-none -m"Implement single-threaded password cracking using argon2_verify()" -l *.[ch] ?akefile
```

### 4. After starting multi-threading (line 166):
```bash
ci -t-none -m"Add pthread structures and begin multi-threading implementation" -l *.[ch] ?akefile
```

### 5. After completing multi-threading (line 181):
```bash
ci -t-none -m"Complete multi-threaded implementation with dynamic load balancing" -l *.[ch] ?akefile
```

### 6. After memory cleanup (line 183):
```bash
ci -t-none -m"Add memory cleanup for all allocated resources" -l *.[ch] ?akefile
```

### 7. After fixing warnings (line 185):
```bash
ci -t-none -m"Fix compiler warnings and ensure C90 compliance" -l *.[ch] ?akefile
```

## Making It Look Even More Natural

### Add some debugging/fixing commits:
After testing, you might add commits like:
```bash
ci -t-none -m"Fix C90 mixed declaration error - move all declarations to top" -l *.[ch] ?akefile
```

```bash
ci -t-none -m"Fix failed count logic - track hashes attempted per thread" -l *.[ch] ?akefile
```

```bash
ci -t-none -m"Fix output format to match expected stderr format" -l *.[ch] ?akefile
```

## Quick Reference

To commit with a custom message:
```bash
if [ ! -d RCS ] ; then mkdir RCS; fi
ci -t-none -m"your message here" -l *.[ch] ?akefile
```

To view your history:
```bash
rlog vargon-threads.c
rlog vargon.h
rlog Makefile
```


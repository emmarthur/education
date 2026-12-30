#include "types.h"
#include "x86.h"
#include "defs.h"
#include "date.h"
#include "param.h"
#include "memlayout.h"
#include "mmu.h"
#include "proc.h"

int
sys_fork(void)
{
  return fork();
}

int
sys_exit(void)
{
  exit();
  return 0;  // not reached
}

int
sys_wait(void)
{
  return wait();
}

int
sys_kill(void)
{
  int pid;

  if(argint(0, &pid) < 0)
    return -1;
  return kill(pid);
}

int
sys_getpid(void)
{
  return myproc()->pid;
}

#ifdef GETPPID
int
sys_getppid(void)
{
    int ppid = 1;

    if (myproc()->parent) {
        ppid = myproc()->parent->pid;
    }
    return ppid;
}
#endif // GETPPID

int
sys_sbrk(void)
{
  int addr;
  int n;

  if(argint(0, &n) < 0)
    return -1;
  addr = myproc()->sz;
  if(growproc(n) < 0)
    return -1;
  return addr;
}

int
sys_sleep(void)
{
  int n;
  uint ticks0;

  if(argint(0, &n) < 0)
    return -1;
  acquire(&tickslock);
  ticks0 = ticks;
  while(ticks - ticks0 < n){
    if(myproc()->killed){
      release(&tickslock);
      return -1;
    }
    sleep(&ticks, &tickslock);
  }
  release(&tickslock);
  return 0;
}

#ifdef PROC_TIMES
// I created this helper function for Part 2 called suptime() 
// I can call it from anywhere in the kernel, not just as a system call
// This makes it reusable for time tracking in the scheduler
int 
suptime(void){
  uint xticks;

  acquire(&tickslock);  // I need to lock to safely read ticks
  xticks = ticks;       // I get the current tick count
  release(&tickslock);
  return xticks;       // I return the number of ticks since system start
}

#endif // PROC_TIMES

// return how many clock tick interrupts have occurred
// since start.

int
sys_uptime(void)
{
#ifdef PROC_TIMES
  // I use my suptime() helper function for Part 2
  // This avoids duplicating code
  return suptime();
#else
# error PROC_TIMES must be defined to use suptime() in sys_uptime()
  return -1; // This line won't be reached due to error above
#endif // PROC_TIMES
}

#ifdef CPS
int
sys_cps(void)
{
    proc_cps();
    return 0;
}
#endif // CPS

#ifdef LOTTERY
// I implemented this system call wrapper for Part 7
// This is the system call interface that user programs call
int
sys_renice(void)
{
  int new_nice_value;
  int pid;
  // I get the first argument (nice value) from user space
  if(argint(0, &new_nice_value) < 0)
    return -1;
  // I get the second argument (pid) from user space
  if(argint(1, &pid) < 0)
    return -1;
  // I call the actual renice() function in proc.c to do the work
  return renice(new_nice_value, pid);
}
#endif // LOTTERY

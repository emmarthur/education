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

// I created this helper function that can be called from kernel code
// It does the same thing as sys_uptime() but doesn't have the system call wrapper
int
suptime(void)
{
  uint xticks;

  acquire(&tickslock);
  xticks = ticks;
  release(&tickslock);
  return xticks;
}

// return how many clock tick interrupts have occurred
// since start.
int
sys_uptime(void)
{
  return suptime();  // I'm calling my helper function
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
#ifndef __PROC_H
# define __PROC_H
// I added header guards to prevent multiple inclusions - this is multi-include protection
// that I implemented for Part 2

#ifdef PROC_TIMES
# include "date.h"
// I include date.h here because I need the rtcdate struct for time tracking (Part 2)
#endif // PROC_TIMES

#ifdef LOTTERY
  // I define these nice value constants for the lottery scheduler (Part 6)
  // These control the range of nice values that processes can have
  #define DEFAULT_NICE_VALUE 20  // Every new process starts with this nice value
  #define MAX_NICE_VALUE 50      // Maximum nice value allowed (higher = more CPU time)
  #define MIN_NICE_VALUE 1       // Minimum nice value allowed (lower = less CPU time)
#endif // LOTTERY

// Per-CPU state
struct cpu {
  uchar apicid;                // Local APIC ID
  struct context *scheduler;   // swtch() here to enter scheduler
  struct taskstate ts;         // Used by x86 to find stack for interrupt
  struct segdesc gdt[NSEGS];   // x86 global descriptor table
  volatile uint started;       // Has the CPU started?
  int ncli;                    // Depth of pushcli nesting.
  int intena;                  // Were interrupts enabled before pushcli?
  struct proc *proc;           // The process running on this cpu or null
};

extern struct cpu cpus[NCPU];
extern int ncpu;

//PAGEBREAK: 17
// Saved registers for kernel context switches.
// Don't need to save all the segment registers (%cs, etc),
// because they are constant across kernel contexts.
// Don't need to save %eax, %ecx, %edx, because the
// x86 convention is that the caller has saved them.
// Contexts are stored at the bottom of the stack they
// describe; the stack pointer is the address of the context.
// The layout of the context matches the layout of the stack in swtch.S
// at the "Switch stacks" comment. Switch doesn't save eip explicitly,
// but it is on the stack and allocproc() manipulates it.
struct context {
  uint edi;
  uint esi;
  uint ebx;
  uint ebp;
  uint eip;
};

enum procstate { UNUSED, EMBRYO, SLEEPING, RUNNABLE, RUNNING, ZOMBIE };

// Per-process state
struct proc {
  uint sz;                     // Size of process memory (bytes)
  pde_t* pgdir;                // Page table
  char *kstack;                // Bottom of kernel stack for this process
  enum procstate state;        // Process state
  int pid;                     // Process ID
  struct proc *parent;         // Parent process
  struct trapframe *tf;        // Trap frame for current syscall
  struct context *context;     // swtch() here to run process
  void *chan;                  // If non-zero, sleeping on chan
  int killed;                  // If non-zero, have been killed
  struct file *ofile[NOFILE];  // Open files
  struct inode *cwd;           // Current directory
  char name[16];               // Process name (debugging)
#ifdef PROC_TIMES
  // I added these four members for Part 2 to track process timing information
  struct rtcdate begin_date;  // I store when this process was first created
  unsigned int ticks_total;    // I track the total CPU time this process has used
  unsigned int ticks_begin;    // I use this to calculate ticks when process starts running
  unsigned int sched_times;    // I count how many times this process has been scheduled
#endif // PROC_TIMES
# ifdef LOTTERY
  // I added this member for Part 6 to support lottery scheduling
  // The nice value determines how many "tickets" this process gets in the lottery
  int nice_value;
# endif // LOTTERY
};

// Process memory is laid out contiguously, low addresses first:
//   text
//   original data and bss
//   fixed-size stack
//   expandable heap



#endif // __PROC_H
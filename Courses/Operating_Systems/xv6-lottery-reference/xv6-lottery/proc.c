#include "types.h"
#include "defs.h"
#include "param.h"
#include "memlayout.h"
#include "mmu.h"
#include "x86.h"
#include "proc.h"
#include "spinlock.h"

#ifdef LOTTERY
#include "rand.h"
#endif // LOTTERY

struct {
  struct spinlock lock;
  struct proc proc[NPROC];
} ptable;

static struct proc *initproc;

int nextpid = 1;
extern void forkret(void);
extern void trapret(void);

static void wakeup1(void *chan);

static char *states[] = {
    [UNUSED]    "unused",
    [EMBRYO]    "embryo",
    [SLEEPING]  "sleep ",
    [RUNNABLE]  "runble",
    [RUNNING]   "run   ",
    [ZOMBIE]    "zombie"
};

void
pinit(void)
{
  initlock(&ptable.lock, "ptable");
}

// Must be called with interrupts disabled
int
cpuid() {
  return mycpu()-cpus;
}

// Must be called with interrupts disabled to avoid the caller being
// rescheduled between reading lapicid and running through the loop.
struct cpu*
mycpu(void)
{
  int apicid, i;
  
  if(readeflags()&FL_IF)
    panic("mycpu called with interrupts enabled\n");
  
  apicid = lapicid();
  // APIC IDs are not guaranteed to be contiguous. Maybe we should have
  // a reverse map, or reserve a register to store &cpus[i].
  for (i = 0; i < ncpu; ++i) {
    if (cpus[i].apicid == apicid)
      return &cpus[i];
  }
  panic("unknown apicid\n");
}

// Disable interrupts so that we are not rescheduled
// while reading proc from the cpu structure
struct proc*
myproc(void) {
  struct cpu *c;
  struct proc *p;
  pushcli();
  c = mycpu();
  p = c->proc;
  popcli();
  return p;
}

//PAGEBREAK: 32
// Look in the process table for an UNUSED proc.
// If found, change state to EMBRYO and initialize
// state required to run in the kernel.
// Otherwise return 0.
static struct proc*
allocproc(void)
{
  struct proc *p;
  char *sp;

  acquire(&ptable.lock);

  for(p = ptable.proc; p < &ptable.proc[NPROC]; p++)
    if(p->state == UNUSED)
      goto found;

  release(&ptable.lock);
  return 0;

found:
  p->state = EMBRYO;
  p->pid = nextpid++;

  release(&ptable.lock);

  // Allocate kernel stack.
  if((p->kstack = kalloc()) == 0){
    p->state = UNUSED;
    return 0;
  }
  sp = p->kstack + KSTACKSIZE;

  // Leave room for trap frame.
  sp -= sizeof *p->tf;
  p->tf = (struct trapframe*)sp;

  // Set up new context to start executing at forkret,
  // which returns to trapret.
  sp -= 4;
  *(uint*)sp = (uint)trapret;

  sp -= sizeof *p->context;
  p->context = (struct context*)sp;
  memset(p->context, 0, sizeof *p->context);
  p->context->eip = (uint)forkret;

#ifdef PROC_TIMES
  // I'm initializing the time tracking members for this new process
  cmostime(&p->begin_date);  // I get the current date/time from CMOS clock
  p->ticks_total = 0;        // I start with zero total ticks
  p->ticks_begin = 0;        // I start with zero begin ticks
  p->sched_times = 0;        // I start with zero schedule count
#endif // PROC_TIMES

#ifdef LOTTERY
   // I'm initializing the nice value to the default for new processes
  p->nice_value = DEFAULT_NICE_VALUE;
#endif // LOTTERY
    
    return p;
  
  return p;
}

//PAGEBREAK: 32
// Set up first user process.
void
userinit(void)
{
  struct proc *p;
  extern char _binary_initcode_start[], _binary_initcode_size[];

  p = allocproc();
  
  initproc = p;
  if((p->pgdir = setupkvm()) == 0)
    panic("userinit: out of memory?");
  inituvm(p->pgdir, _binary_initcode_start, (int)_binary_initcode_size);
  p->sz = PGSIZE;
  memset(p->tf, 0, sizeof(*p->tf));
  p->tf->cs = (SEG_UCODE << 3) | DPL_USER;
  p->tf->ds = (SEG_UDATA << 3) | DPL_USER;
  p->tf->es = p->tf->ds;
  p->tf->ss = p->tf->ds;
  p->tf->eflags = FL_IF;
  p->tf->esp = PGSIZE;
  p->tf->eip = 0;  // beginning of initcode.S

  safestrcpy(p->name, "initcode", sizeof(p->name));
  p->cwd = namei("/");

  // this assignment to p->state lets other cores
  // run this process. the acquire forces the above
  // writes to be visible, and the lock is also needed
  // because the assignment might not be atomic.
  acquire(&ptable.lock);

  p->state = RUNNABLE;

  release(&ptable.lock);
}

// Grow current process's memory by n bytes.
// Return 0 on success, -1 on failure.
int
growproc(int n)
{
  uint sz;
  struct proc *curproc = myproc();

  sz = curproc->sz;
  if(n > 0){
    if((sz = allocuvm(curproc->pgdir, sz, sz + n)) == 0)
      return -1;
  } else if(n < 0){
    if((sz = deallocuvm(curproc->pgdir, sz, sz + n)) == 0)
      return -1;
  }
  curproc->sz = sz;
  switchuvm(curproc);
  return 0;
}

// Create a new process copying p as the parent.
// Sets up stack to return as if from system call.
// Caller must set state of returned proc to RUNNABLE.
int
fork(void)
{
  int i, pid;
  struct proc *np;
  struct proc *curproc = myproc();

  // Allocate process.
  if((np = allocproc()) == 0){
    return -1;
  }

  // Copy process state from proc.
  if((np->pgdir = copyuvm(curproc->pgdir, curproc->sz)) == 0){
    kfree(np->kstack);
    np->kstack = 0;
    np->state = UNUSED;
    return -1;
  }
  np->sz = curproc->sz;
  np->parent = curproc;
  *np->tf = *curproc->tf;

  #ifdef LOTTERY
  // I'm making the child inherit the nice value from its parent
   np->nice_value = curproc->nice_value;
  #endif // LOTTERY

  // Clear %eax so that fork returns 0 in the child.
  np->tf->eax = 0;

  for(i = 0; i < NOFILE; i++)
    if(curproc->ofile[i])
      np->ofile[i] = filedup(curproc->ofile[i]);
  np->cwd = idup(curproc->cwd);

  safestrcpy(np->name, curproc->name, sizeof(curproc->name));

  pid = np->pid;

  acquire(&ptable.lock);

  np->state = RUNNABLE;
  
#ifdef LOTTERY
  np->nice_value = curproc->nice_value;
#endif // LOTTERY
  
  release(&ptable.lock);

  return pid;
}

// Exit the current process.  Does not return.
// An exited process remains in the zombie state
// until its parent calls wait() to find out it exited.
void
exit(void)
{
  struct proc *curproc = myproc();
  struct proc *p;
  int fd;

  if(curproc == initproc)
    panic("init exiting");

  // Close all open files.
  for(fd = 0; fd < NOFILE; fd++){
    if(curproc->ofile[fd]){
      fileclose(curproc->ofile[fd]);
      curproc->ofile[fd] = 0;
    }
  }

  begin_op();
  iput(curproc->cwd);
  end_op();
  curproc->cwd = 0;

  acquire(&ptable.lock);

  // Parent might be sleeping in wait().
  wakeup1(curproc->parent);

  // Pass abandoned children to init.
  for(p = ptable.proc; p < &ptable.proc[NPROC]; p++){
    if(p->parent == curproc){
      p->parent = initproc;
      if(p->state == ZOMBIE)
        wakeup1(initproc);
    }
  }

  // Jump into the scheduler, never to return.
  curproc->state = ZOMBIE;
  sched();
  panic("zombie exit");
}

// Wait for a child process to exit and return its pid.
// Return -1 if this process has no children.
int
wait(void)
{
  struct proc *p;
  int havekids, pid;
  struct proc *curproc = myproc();
  
  acquire(&ptable.lock);
  for(;;){
    // Scan through table looking for exited children.
    havekids = 0;
    for(p = ptable.proc; p < &ptable.proc[NPROC]; p++){
      if(p->parent != curproc)
        continue;
      havekids = 1;
      if(p->state == ZOMBIE){
        // Found one.
        pid = p->pid;
        kfree(p->kstack);
        p->kstack = 0;
        freevm(p->pgdir);
        p->pid = 0;
        p->parent = 0;
        p->name[0] = 0;
        p->killed = 0;
        p->state = UNUSED;
        release(&ptable.lock);
        return pid;
      }
    }

    // No point waiting if we don't have any children.
    if(!havekids || curproc->killed){
      release(&ptable.lock);
      return -1;
    }

    // Wait for children to exit.  (See wakeup1 call in proc_exit.)
    sleep(curproc, &ptable.lock);  //DOC: wait-sleep
  }
}

//PAGEBREAK: 42
// Per-CPU process scheduler.
// Each CPU calls scheduler() after setting itself up.
// Scheduler never returns.  It loops, doing:
//  - choose a process to run
//  - swtch to start running that process
//  - eventually that process transfers control
//      via swtch back to the scheduler.
// void
// scheduler(void)
// {

// #ifdef LOTTERY
// //# error When I made the changes to the scheduler function for the LOTTERY
// //# error scheduler, they were extensive. So, instead of having a plethora
// //# error nested, twisted, gnarley, overlapping #ifdef-s for LOTTERY, I just
// //# error #ifdef-ed the entire existing scheduler code and have a block
// //# error of new code just for LOTTERY code.
// //# error Are #ifdefs wonderful or what?
// //# error   You can answer that silently in your head...
// //#endif // LOTTERY
//   struct proc *p;
//   struct cpu *c = mycpu();
//   c->proc = 0;

// //#ifdef LOTTERY
// //# error Notice that this is an infinite loop. The scheduler is always running...
// //#endif // LOTTERY
//    int total_tickets;
//    int winning_ticket;
//    int ticket_accumulator;
//   for( ; ; ) {
//     // Enable interrupts on this processor.
//     sti();

//     // Loop over process table looking for process to run.
//     acquire(&ptable.lock);
//     for(p = ptable.proc; p < &ptable.proc[NPROC]; p++){
//       if(p->state != RUNNABLE)
//         continue;

//       // Switch to chosen process.  It is the process's job
//       // to release ptable.lock and then reacquire it
//       // before jumping back to us.
//       c->proc = p;
//       switchuvm(p);
//       p->state = RUNNING;
      
// #ifdef PROC_TIMES
//       // I'm tracking when this process starts running
//       p->sched_times++;              // I increment the scheduling counter
//       p->ticks_begin = suptime();    // I record the current time
// #endif // PROC_TIMES
      
//       swtch(&(c->scheduler), p->context);
//       switchkvm();

// #ifdef PROC_TIMES
//       // I calculate how long the process ran and add it to the total
//       p->ticks_total += (suptime() - p->ticks_begin);
// #endif // PROC_TIMES
      
//       // Process is done running for now.
//       // It should have changed its p->state before coming back.
//       c->proc = 0;
//     }
//     release(&ptable.lock);

//   }
// }
// // #else 

void
scheduler(void)
{
  #ifdef LOTTERY
    // NEW LOTTERY CODE HERE (not the round-robin)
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
    // OLD ROUND-ROBIN CODE HERE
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
}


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

// Enter scheduler.  Must hold only ptable.lock
// and have changed proc->state. Saves and restores
// intena because intena is a property of this
// kernel thread, not this CPU. It should
// be proc->intena and proc->ncli, but that would
// break in the few places where a lock is held but
// there's no process.
void
sched(void)
{
  int intena;
  struct proc *p = myproc();

  if(!holding(&ptable.lock))
    panic("sched ptable.lock");
  if(mycpu()->ncli != 1)
    panic("sched locks");
  if(p->state == RUNNING)
    panic("sched running");
  if(readeflags()&FL_IF)
    panic("sched interruptible");
  intena = mycpu()->intena;
  swtch(&p->context, mycpu()->scheduler);
  mycpu()->intena = intena;
}

// Give up the CPU for one scheduling round.
void
yield(void)
{
  acquire(&ptable.lock);  //DOC: yieldlock
  myproc()->state = RUNNABLE;
  sched();
  release(&ptable.lock);
}

// A fork child's very first scheduling by scheduler()
// will swtch here.  "Return" to user space.
void
forkret(void)
{
  static int first = 1;
  // Still holding ptable.lock from scheduler.
  release(&ptable.lock);

  if (first) {
    // Some initialization functions must be run in the context
    // of a regular process (e.g., they call sleep), and thus cannot
    // be run from main().
    first = 0;
    iinit(ROOTDEV);
    initlog(ROOTDEV);
  }

  // Return to "caller", actually trapret (see allocproc).
}

// Atomically release lock and sleep on chan.
// Reacquires lock when awakened.
void
sleep(void *chan, struct spinlock *lk)
{
  struct proc *p = myproc();
  
  if(p == 0)
    panic("sleep");

  if(lk == 0)
    panic("sleep without lk");

  // Must acquire ptable.lock in order to
  // change p->state and then call sched.
  // Once we hold ptable.lock, we can be
  // guaranteed that we won't miss any wakeup
  // (wakeup runs with ptable.lock locked),
  // so it's okay to release lk.
  if(lk != &ptable.lock){  //DOC: sleeplock0
    acquire(&ptable.lock);  //DOC: sleeplock1
    release(lk);
  }
  // Go to sleep.
  p->chan = chan;
  p->state = SLEEPING;

  sched();

  // Tidy up.
  p->chan = 0;

  // Reacquire original lock.
  if(lk != &ptable.lock){  //DOC: sleeplock2
    release(&ptable.lock);
    acquire(lk);
  }
}

//PAGEBREAK!
// Wake up all processes sleeping on chan.
// The ptable lock must be held.
static void
wakeup1(void *chan)
{
  struct proc *p;

  for(p = ptable.proc; p < &ptable.proc[NPROC]; p++)
    if(p->state == SLEEPING && p->chan == chan)
      p->state = RUNNABLE;
}

// Wake up all processes sleeping on chan.
void
wakeup(void *chan)
{
  acquire(&ptable.lock);
  wakeup1(chan);
  release(&ptable.lock);
}

// Kill the process with the given pid.
// Process won't exit until it returns
// to user space (see trap in trap.c).
int
kill(int pid)
{
  struct proc *p;

  acquire(&ptable.lock);
  for(p = ptable.proc; p < &ptable.proc[NPROC]; p++){
    if(p->pid == pid){
      p->killed = 1;
      // Wake process from sleep if necessary.
      if(p->state == SLEEPING)
        p->state = RUNNABLE;
      release(&ptable.lock);
      return 0;
    }
  }
  release(&ptable.lock);
  return -1;
}

//PAGEBREAK: 36
// Print a process listing to console.  For debugging.
// Runs when user types ^P on console.
// No lock to avoid wedging a stuck machine further.
void
procdump(void)
{
  int i;
  struct proc *p;
  char *state;
  uint pc[10];

  for(p = ptable.proc; p < &ptable.proc[NPROC]; p++){
    if(p->state == UNUSED)
      continue;
    if(p->state >= 0 && p->state < NELEM(states) && states[p->state])
      state = states[p->state];
    else
      state = "???";
    cprintf("%d %s %s", p->pid, state, p->name);
    if(p->state == SLEEPING){
      getcallerpcs((uint*)p->context->ebp+2, pc);
      for(i=0; i<10 && pc[i] != 0; i++)
        cprintf(" %p", pc[i]);
    }
    cprintf("\n");
  }
}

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

#ifdef CPS
int
proc_cps(void)
{
    int i;
    const char *state = 0x0;

    acquire(&ptable.lock);

    cprintf(
        "pid\tppid\tname\tstate\tsize"
        );
#ifdef PROC_TIMES
        // I'm adding headers for the time tracking columns
        cprintf("\tstart\t\tticks\tscheds");
    #ifdef LOTTERY
        cprintf("\tnice");
    #endif // LOTTERY
#endif // PROC_TIMES
    cprintf("\n");
    for (i = 0; i < NPROC; i++) {
        if (ptable.proc[i].state != UNUSED) {
            if (ptable.proc[i].state >= 0 && ptable.proc[i].state < NELEM(states)
                && states[ptable.proc[i].state]) {
                state = states[ptable.proc[i].state];
            }
            else {
                state = "uknown";
            }
            cprintf("%d\t%d\t%s\t%s\t%u"
                    , ptable.proc[i].pid
                    , ptable.proc[i].parent ? ptable.proc[i].parent->pid : 1
                    , ptable.proc[i].name
                    , state
                    , ptable.proc[i].sz
                );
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
            #ifdef LOTTERY
                    cprintf("\t%d", ptable.proc[i].nice_value);
            #endif // LOTTERY
#endif // PROC_TIMES

            cprintf("\n");
        }
        else {
            // UNUSED process table entry is ignored
        }
    }

    release(&ptable.lock);
    return 0;
}
#endif // CPS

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
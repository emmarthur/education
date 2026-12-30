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
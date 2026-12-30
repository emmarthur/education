// I created this renice command for Part 8
// It changes the nice value of one or more processes by their PID
#include "user.h"
#include "types.h"

int main(int argc, char *argv[])
{
  int pid;
  int new_nice_value;
  // I check if user provided enough arguments (nice value + at least one PID)
  if(argc < 3){
    printf(2, "Usage: renice <nice_value> <pid>\n");
    exit();
  }
  // I parse the nice value from the first argument
  new_nice_value = atoi(argv[1]);
  // I loop through all the PIDs provided (argv[2], argv[3], etc.)
  for (int i = 2; i < argc; i++){
    pid = atoi(argv[i]);
    // I change the nice value for each PID
    renice(new_nice_value, pid);
  }
  exit();
}
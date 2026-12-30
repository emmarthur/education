// I created this nice command for Part 8
// It sets the nice value of the current process, then execs a program
#include "user.h"
#include "rand.h"
#include "stat.h"
#include "types.h"

int main(int argc, char *argv[])
{
  int pid;
  int new_nice_value;
  // I check if user provided enough arguments (nice value + command)
  if(argc < 3){
    printf(2, "Usage: nice <nice_value> <command> [args...]\n");
    exit();
  }
  // I parse the nice value from the first argument
  new_nice_value = atoi(argv[1]);
  // I get my own process ID
  pid = getpid();
  // I change my own nice value before execing the command
  if(renice(new_nice_value, pid) != 0){
    printf(2, "nice: renice failed\n");
    exit();
  }
  // I exec the command from argv[2] onwards
  // This replaces my process with the new program
  exec(argv[2], &argv[2]);
  // If exec returns, it failed
  printf(2, "nice: exec failed\n");
  exit();
}
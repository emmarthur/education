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
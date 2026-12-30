// I created this random command for Part 5
// It demonstrates the rand() and srand() functions I implemented
#include "types.h"
#include "stat.h"
#include "user.h"

int main(int argc, char *argv[])
{
    // I check if user provided a seed value for Part 5
    // If they did, I seed the random number generator with it
    if (argc > 1) {
        srand(atoi(argv[1]));
    }
    // I loop 10 times and print random numbers
    // If I use the same seed, I'll get the same sequence (pseudo-random!)
    for (int i = 0; i < 10; i++) {
        printf(1, "Random number is: %d\n",  rand());
    }
    exit();
    return 0;
}
// I'm implementing a pseudo-random number generator based on the standard rand() example
// This implementation is based on the example from man 3 rand

#include "rand.h"

// I'm using a static variable to store the random seed state
static unsigned long next = 1;

// I'm implementing rand() to return a pseudo-random number between 0 and RAND_MAX-1
int
rand(void)
{
    // I use a linear congruential generator algorithm
    next = next * 1103515245 + 12345;
    // I return the upper bits, scaled to RAND_MAX
    return (unsigned int)(next / 65536) % RAND_MAX;
}

// I'm implementing srand() to set the seed for the random number generator
void
srand(unsigned int seed)
{
    // I set the internal state to the provided seed
    next = seed;
}


// I implemented the rand() and srand() functions for Part 4
// I'm using a linear congruential generator algorithm
#include "rand.h"

static unsigned long next = 1;  // I keep the seed state static so it persists between calls

int rand(void) {
    // I use the linear congruential generator formula for Part 4
    // This generates a pseudo-random sequence
    next = next * 1103515245 + 12345;
    // I return the result modulo RAND_MAX
    return((unsigned)(next/65536) % RAND_MAX);
}

void srand(unsigned int seed) {
    // I set the seed for the random number generator
    // Same seed = same sequence (pseudo-random!)
    next = seed;
}
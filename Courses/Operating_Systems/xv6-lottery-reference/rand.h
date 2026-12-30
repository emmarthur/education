#ifndef _RAND_H
#define _RAND_H

// I'm defining RAND_MAX as 2^31 for the random number generator
#define RAND_MAX (1 << 31)

// I'm declaring the random number generator functions
int rand(void);
void srand(unsigned int seed);

#endif // _RAND_H


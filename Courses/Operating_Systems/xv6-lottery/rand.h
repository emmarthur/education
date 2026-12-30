// I created this header for Part 4 to declare the rand() and srand() functions
#ifndef RAND_H
#define RAND_H

// I define RAND_MAX as 2^31 for Part 4
#define RAND_MAX (1 << 31)

// I declare rand() which returns a pseudo-random integer
int rand(void);
// I declare srand() which seeds the random number generator
void srand(unsigned int seed);

#endif // RAND_H
#include "lib.h"
#include <numeric>

void stdLibReduction(float* input, float* output, int length)
{
  int size = sizeof(float*)*length;
  output[0] = std::accumulate(input, input+length, 0);
}

int main(int argc, char ** argv)
{
  functionHandler(argc, argv, stdLibReduction);
}

#include "lib.h"
#include <numeric>

void stdLibReduction(float* input, double* output, int length)
{
  int size = sizeof(float*)*length;
  output[0] = std::reduce(input, input+length, 0.0);
}

int main(int argc, char ** argv)
{
  const char* name = "std::reduce";
  functionHandler(argc, argv, stdLibReduction, name);
}

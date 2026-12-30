#include "lib.h"
#include <numeric>

void stdLibAccumulate(float* input, double* output, int length)
{
  int size = sizeof(float*)*length;
  output[0] = std::accumulate(input, input+length, 0.0);
}

int main(int argc, char ** argv)
{
  const char* name = "std::accumulate";
  functionHandler(argc, argv, stdLibAccumulate, name);
}

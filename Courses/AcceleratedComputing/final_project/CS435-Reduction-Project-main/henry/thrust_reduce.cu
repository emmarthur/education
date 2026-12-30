#include "lib.h"


void parallelCuda(float *input, double* output, int length)
{
  // This doesn't do anything really! It's all in lib.cpp
}

int main(int argc, char ** argv)
{
  const char* name = "thrust::reduce";
  functionHandler(argc, argv, parallelCuda, name);
}

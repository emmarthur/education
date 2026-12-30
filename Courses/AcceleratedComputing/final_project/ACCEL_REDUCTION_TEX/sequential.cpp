#include "lib.h"

void simpleReduction(float* input, double* output, int size)
{
  double acc = 0.0f; 
  for (int i = 0; i < size; ++i)
  {
    acc += input[i];
  }
  *output = acc;
}

int main(int argc, char ** argv)
{
  const char* name = "sequential";
  functionHandler(argc, argv, simpleReduction, name);
}

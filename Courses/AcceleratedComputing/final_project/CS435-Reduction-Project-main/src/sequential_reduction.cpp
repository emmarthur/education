#include <functional>

template <typename BinaryOperator>

// Generalized form of sequential_reduction
float sequential_reduction(float* input, int n,
    BinaryOperator operator
  )
{
  acc = 0.0f
  for(i = 0; i < n; ++i)
    acc = operator(sum, input[i]);
  return acc;
}

float sequential_sum_reduction(float* input, int n)
{
  return sequential_reduction(input, n std::plus<float>());
}

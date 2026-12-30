__global__ void SimpleSumReductionKernel(float* input, float* output)
{
  // Suffers from a high degree of control divergence
  // [1, 2, 3, 4,  5, 6,  7, 8] stride = 1
  // [3, _, 7, _, 11, _, 15, _] stride = 2
  // [10, _, _, _, 26, _, _, _] stride = 4
  // [36, _, _, _, _, _, _ , _] stride = 8 == blockDim.x, end reduction.
  unsigned int i = 2*threadIdx.x;
  for (unsigned int stride = 1, stride <= blockDim.x; stride *= 2)
  {
    if (threadIdx.x % stride == 0)
    {
      input[i] = input[i + stride];
    }
    __syncthreads();
  }
  if (threadIdx.x == 0)
  {
    *output = input[0];
  }
}

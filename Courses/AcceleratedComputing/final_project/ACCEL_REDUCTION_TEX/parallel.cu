#include <cstring>
#define THREADS_X 1024

#include "lib.h"
#include "math.h"
#include <cstdio>

static cudaError_t err;
#define PROTECTED_CUDAMALLOC(dest, size) \
  err = cudaMalloc((void **) &dest, size); \
  if (err != cudaSuccess) { \
    printf("%s in %s at line %d\n", \
        cudaGetErrorString(err), \
        __FILE__, \
        __LINE__ \
    ); \
    exit(EXIT_FAILURE); \
  } \


__global__ void simpleParallelKernel(float* input, double* block_output, int length)
{

  unsigned int b_idx = blockIdx.x;  
  unsigned int start_idx = b_idx * (THREADS_X*2);
  unsigned int i = 2*threadIdx.x+start_idx;
  // Stride through the block
  for (unsigned int stride = 1; stride <= blockDim.x; stride *= 2)
  {
    if (threadIdx.x % stride == 0 && (i + stride) < length)
    {
      input[i] += input[i + stride];
    }
    __syncthreads();
  }
  // Last thread adds to the block results
  if (threadIdx.x == 0)
  {
    block_output[b_idx] = static_cast<double>(input[start_idx]);
  }
}

__global__ void sumResults(double* block_output, double* output, int length)
{
  int blocks_x = ceil((float)length / (THREADS_X*2));
  unsigned int i = 2*threadIdx.x;

  for (unsigned int stride = 1; stride <= blockDim.x; stride *= 2)
  {
    if (threadIdx.x % stride == 0 && (i + stride) < blocks_x)
    {
      block_output[i] += block_output[i + stride];
    }
    __syncthreads();
  }
  if (threadIdx.x == 0)
  {
    *output = block_output[0];
  }
}

void parallelCuda(float* input_d, double* output_d, int length)
{
  double *block_output_d, *block_output_h;
  int blocks_x = ceil((float)length / (THREADS_X*2));
  PROTECTED_CUDAMALLOC(block_output_d, blocks_x*sizeof(double))

  block_output_h = (double*)malloc(blocks_x*sizeof(double));
  memset(block_output_h, 0, blocks_x*sizeof(double));

  cudaMemcpy(block_output_d, block_output_h, blocks_x*sizeof(double), cudaMemcpyHostToDevice);

  dim3 dimBlock(THREADS_X);
  dim3 dimGrid(blocks_x);

  simpleParallelKernel<<<dimGrid, dimBlock>>>(input_d, block_output_d, length);
  sumResults<<<1, blocks_x>>>(block_output_d, output_d, length);

  cudaFree((void*) block_output_d);
  free(block_output_h);
}

int main(int argc, char ** argv)
{
  const char* name = "parallel_cuda";
  functionHandler(argc, argv, parallelCuda, name);
}

/*
 * Bottleneck: control divergence (minimized via sequential addressing, Fig. 10.8).
 * Textbook setup: one block, <<<1, BLOCK_DIM>>>, 1 <= N <= 2*BLOCK_DIM (2048).
 *
 * cd control_divergence
 * nvcc -O2 -o reduction_sa reduction_sa.cu
 * ./reduction_sa [N] [timing_runs]
 */

#include <stdio.h>
#include <stdlib.h>
#include <cuda_runtime.h>

#define BLOCK_DIM 1024
#define DEFAULT_TIMING_RUNS 20

static void check_cuda(cudaError_t e, const char *msg) {
  if (e != cudaSuccess) {
    fprintf(stderr, "%s: %s\n", msg, cudaGetErrorString(e));
    exit(EXIT_FAILURE);
  }
}

typedef struct {
  float ms;
  float sum;
} ReductionRunResult;

/* Fig. 10.8: contiguous active threads (less control divergence). */
__global__ void ReduceSequentialAddressingKernel(float *input) {
  unsigned int i = threadIdx.x;
  for (unsigned int stride = blockDim.x; stride > 0; stride /= 2) {
    if (threadIdx.x < stride)
      input[i] += input[i + stride];
    __syncthreads();
  }
}

static void reset_device_input(float *d_in, const float *h_in) {
  check_cuda(cudaMemcpy(d_in, h_in, 2 * BLOCK_DIM * sizeof(float),
                        cudaMemcpyHostToDevice),
             "cudaMemcpy H2D reset");
}

static float read_sum(float *d_in) {
  float sum = 0.0f;
  check_cuda(cudaMemcpy(&sum, d_in, sizeof(float), cudaMemcpyDeviceToHost),
             "cudaMemcpy D2H sum");
  return sum;
}

static ReductionRunResult run_sequential_addressing_reduction(float *d_in,
                                                              const float *h_in,
                                                              cudaEvent_t start,
                                                              cudaEvent_t stop) {
  reset_device_input(d_in, h_in);
  check_cuda(cudaEventRecord(start), "cudaEventRecord start sequential addressing");
  ReduceSequentialAddressingKernel<<<1, BLOCK_DIM>>>(d_in);
  check_cuda(cudaGetLastError(), "launch sequential addressing reduction");
  check_cuda(cudaEventRecord(stop), "cudaEventRecord stop sequential addressing");
  check_cuda(cudaEventSynchronize(stop),
             "cudaEventSynchronize stop sequential addressing");
  float ms = 0.0f;
  check_cuda(cudaEventElapsedTime(&ms, start, stop),
             "elapsed sequential addressing");
  ReductionRunResult result;
  result.ms = ms;
  result.sum = read_sum(d_in);
  return result;
}

int main(int argc, char **argv) {
  unsigned int N = (argc > 1) ? (unsigned int)atoi(argv[1]) : (2 * BLOCK_DIM);
  int timing_runs =
      (argc > 2) ? atoi(argv[2]) : DEFAULT_TIMING_RUNS;
  if (N == 0 || N > 2 * BLOCK_DIM || timing_runs < 1) {
    fprintf(stderr, "Usage: %s [N] [timing_runs]\n", argv[0]);
    fprintf(stderr, "  1 <= N <= %u (default %u); timing_runs >= 1 (default %d)\n",
            2 * BLOCK_DIM, 2 * BLOCK_DIM, DEFAULT_TIMING_RUNS);
    return EXIT_FAILURE;
  }

  float *h_in = (float *)malloc(2 * BLOCK_DIM * sizeof(float));
  if (!h_in) {
    perror("malloc");
    return EXIT_FAILURE;
  }
  for (unsigned int i = 0; i < 2 * BLOCK_DIM; i++)
    h_in[i] = (i < N) ? 1.0f : 0.0f;

  float *d_in = NULL;
  check_cuda(cudaMalloc((void **)&d_in, 2 * BLOCK_DIM * sizeof(float)),
             "cudaMalloc d_in");
  reset_device_input(d_in, h_in);

  cudaEvent_t start, stop;
  check_cuda(cudaEventCreate(&start), "cudaEventCreate start");
  check_cuda(cudaEventCreate(&stop), "cudaEventCreate stop");

  float total_ms = 0.0f;
  float sum = 0.0f;

  for (int rep = 0; rep < timing_runs; rep++) {
    ReductionRunResult r =
        run_sequential_addressing_reduction(d_in, h_in, start, stop);
    total_ms += r.ms;
    sum = r.sum;
  }

  float avg_ms = total_ms / (float)timing_runs;

  printf("N=%u  block_dim=%u  grid=1  (expected sum %u)  averaged over %d runs\n",
         N, BLOCK_DIM, N, timing_runs);
  printf("Sequential addressing (Fig. 10.8): %.3f ms avg  sum: %f\n", avg_ms,
         sum);

  cudaEventDestroy(start);
  cudaEventDestroy(stop);
  cudaFree(d_in);
  free(h_in);
  return 0;
}
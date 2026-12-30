#include "reduction_utils.cuh"

#define BLOCK_DIM COARSENED_BLOCK_DIM
#define COARSE_FACTOR COARSENED_COARSE_FACTOR

__global__ void threadCoarsenedSumReductionKernel(float *input, float *output,
                                                 size_t n) {
	size_t segment = (size_t)COARSE_FACTOR * 2 * blockDim.x * blockIdx.x;
	size_t i = segment + threadIdx.x;
	float partialSum = 0.f;

	for (unsigned int c = 0; c < COARSE_FACTOR * 2; ++c) {
		size_t index = i + (size_t)c * blockDim.x;
		if (index < n) {
			partialSum += input[index];
		}
	}

	__shared__ float input_s[BLOCK_DIM];
	unsigned int t = threadIdx.x;
	input_s[t] = partialSum;

	for (unsigned int stride = blockDim.x / 2; stride > 0; stride /= 2) {
		__syncthreads();
		if (threadIdx.x < stride) {
			input_s[t] += input_s[t + stride];
		}
	}
	__syncthreads();
	if (threadIdx.x == 0) {
		atomicAdd(output, input_s[0]);
	}
}

void launch_thread_coarsened(reduction_contents *r) {
	const size_t elementsPerBlock = (size_t)COARSE_FACTOR * 2 * BLOCK_DIM;
	const size_t blocks = (r->length + elementsPerBlock - 1) / elementsPerBlock;
	dim3 dimGrid(blocks, 1, 1);
	dim3 dimBlock(BLOCK_DIM, 1, 1);
	threadCoarsenedSumReductionKernel<<<dimGrid, dimBlock>>>(
	    r->d_input, r->d_output, r->length);
	check_cuda(cudaGetLastError(), "launch thread-coarsened reduction");
}

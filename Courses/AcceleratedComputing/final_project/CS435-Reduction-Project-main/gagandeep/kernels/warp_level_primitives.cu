#include "reduction_utils.cuh"

__global__ void warpLevelSumReductionKernel(float *input, float *output) {
	__shared__ float input_s[MAX_BLOCK_DIM];
	unsigned int t = threadIdx.x;
	input_s[t] = input[t] + input[t + blockDim.x];

	for (unsigned int stride = blockDim.x / 2; stride >= WARP_SIZE;
	     stride /= 2) {
		__syncthreads();
		if (threadIdx.x < stride) {
			input_s[t] += input_s[t + stride];
		}
	}
	__syncthreads();
	if (warpIdx() == 0) {
		float partialSum = input_s[t];
		partialSum = warp_reduce(partialSum);
		if (threadIdx.x == 0) {
			*output = partialSum;
		}
	}
}

void launch_warp_level(reduction_contents *r) {
	dim3 dimGrid(1, 1, 1);
	dim3 dimBlock(r->length / 2, 1, 1);
	warpLevelSumReductionKernel<<<dimGrid, dimBlock>>>(r->d_input, r->d_output);
	check_cuda(cudaGetLastError(), "launch warp-level reduction");
}

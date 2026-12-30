/* HW3 Q3 — vector add benchmark (textbook Figure 2.10 kernel) */

#include <cuda_runtime.h>
#include <stdio.h>
#include <stdlib.h>

__global__ void vecAddKernel(float *A, float *B, float *C, int n) {
    int i = threadIdx.x + blockDim.x * blockIdx.x;
    if (i < n)
        C[i] = A[i] + B[i];
}

int main(int argc, char **argv) {
    int n = 1000;
    if (argc >= 2)
        n = atoi(argv[1]);

    size_t bytes = (size_t)n * sizeof(float);
    float *d_A, *d_B, *d_C;

    cudaMalloc(&d_A, bytes);
    cudaMalloc(&d_B, bytes);
    cudaMalloc(&d_C, bytes);

    int threads = 256;
    int blocks = (n + threads - 1) / threads;
    cudaEvent_t start, stop;
    cudaEventCreate(&start);
    cudaEventCreate(&stop);
    cudaEventRecord(start);
    const int reps = 10000;
    for (int r = 0; r < reps; r++) {
        vecAddKernel<<<blocks, threads>>>(d_A, d_B, d_C, n);
    }
    cudaEventRecord(stop);
    cudaEventSynchronize(stop);
    float ms = 0.f;
    cudaEventElapsedTime(&ms, start, stop);
    printf("kernel time: %.4f ms\n", ms);
    printf("GFLOP/s: %.4f\n", (double)reps * n / (ms / 1000.0) / 1e9);
    cudaDeviceSynchronize();
    cudaEventDestroy(start);
    cudaEventDestroy(stop);

    cudaError_t err = cudaGetLastError();
    if (err != cudaSuccess) {
        fprintf(stderr, "CUDA error: %s\n", cudaGetErrorString(err));
        return 1;
    }

    cudaFree(d_A);
    cudaFree(d_B);
    cudaFree(d_C);
    printf("ok (n=%d)\n", n);
    return 0;
}

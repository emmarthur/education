#include <stdio.h>
#include <stdlib.h>
#include <time.h>
#include <cuda_runtime.h>

__global__ void matmul_kernel(const float *A, const float *B, float *C, int N) {
    int row = blockIdx.y * blockDim.y + threadIdx.y;
    int col = blockIdx.x * blockDim.x + threadIdx.x;
    if (row >= N || col >= N) return;
    float sum = 0.0f;
    for (int k = 0; k < N; k++){
        sum += A[row * N + k] * B[k * N + col];
    }

    C[row * N + col] = sum;
}

void init_mat(float *M, int N, float value) {
    for (int i = 0; i < N; i++)
        for (int j = 0; j < N; j++)
            M[i * N + j] = value;
}

int main(int argc, char **argv) {
    if (argc != 2) {
        printf("Usage: %s <matrix_size>\n", argv[0]);
        return 1;
    }
    int N = atoi(argv[1]);
    if (N <= 0) {
        printf("N must be positive\n");
        return 1;
    }
    size_t bytes = (size_t)N * (size_t)N * sizeof(float);
    float *A = (float *)malloc(bytes);
    float *B = (float *)malloc(bytes);
    float *C = (float *)malloc(bytes);
    if (!A || !B || !C) {
        fprintf(stderr, "Failed to allocate memory\n");
        free(A);
        free(B);
        free(C);
        return 1;
    }
    init_mat(A, N, 1.0f);
    init_mat(B, N, 1.0f);
    init_mat(C, N, 0.0f);
    float *d_A, *d_B, *d_C;
    cudaMalloc((void **)&d_A, bytes);
    cudaMalloc((void **)&d_B, bytes);
    cudaMalloc((void **)&d_C, bytes);
    cudaMemcpy(d_A, A, bytes, cudaMemcpyHostToDevice);
    cudaMemcpy(d_B, B, bytes, cudaMemcpyHostToDevice);
    cudaMemcpy(d_C, C, bytes, cudaMemcpyHostToDevice);
    dim3 block(16, 16);
    dim3 grid((N + block.x - 1) / block.x, (N + block.y - 1) / block.y);
    clock_t t0 = clock();
    matmul_kernel<<<grid, block>>>(d_A, d_B, d_C, N);
    cudaDeviceSynchronize();
    clock_t t1 = clock();   
    printf("Time taken: %f seconds\n", (float)(t1 - t0) / CLOCKS_PER_SEC);
    cudaMemcpy(C, d_C, bytes, cudaMemcpyDeviceToHost);
    cudaFree(d_A);
    cudaFree(d_B);
    cudaFree(d_C);
    free(A);
    free(B);
    free(C);
    return 0;
}
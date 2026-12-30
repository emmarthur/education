#include <stdio.h>
#include <stdlib.h>
#include <time.h>


void init_mat(float *M, int N, float value){
    for (int i = 0; i < N; i++){
        for (int j = 0; j < N; j++){
            M[i*N + j] = value;
        }
    }
}

void matmul(float *A, float *B, float *C, int N) {
#pragma acc parallel loop
        for (int i = 0; i < N; i++) {
#pragma acc loop
            for (int j = 0; j < N; j++) {
                float sum = 0.0f;
                for (int k = 0; k < N; k++) {
                    float a = A[i * N + k];
                    float b = B[k * N + j];
                    sum += a * b;
                }
                C[i * N + j] = sum;
            }
        }
    }

int main(int argc, char **argv) {
    if (argc !=2){
        printf("Usage: %s <matrix_size>\n", argv[0]);
        return 1;
    }

    int N = atoi(argv[1]);
    if (N <= 0){
        printf("N must be positive\n");
        return 1;
    }
    size_t bytes = (size_t)N * (size_t)N * sizeof(float);
    float *A = malloc(bytes);
    float *B = malloc(bytes);
    float *C = malloc(bytes);
    if (!A || !B || !C) {
        fprintf(stderr, "malloc failed\n");
        free(A);
        free(B);
        free(C);
        return 1;
    }
    init_mat(A, N, 1.0);
    init_mat(B, N, 1.0);
    init_mat(C, N, 0.0);

    #pragma acc data copyin(A[0 : N * N], B[0 : N * N]) copy(C[0 : N * N])
    {
        clock_t t0 = clock();
        matmul(A, B, C, N);
        clock_t t1 = clock();
        float time = (float)(t1 - t0) / CLOCKS_PER_SEC;
        printf("Time taken: %f seconds\n", time);
    }
    free(A);
    free(B);
    free(C);
    return 0;
}
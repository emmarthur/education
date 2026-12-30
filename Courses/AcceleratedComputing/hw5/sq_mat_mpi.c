#include <stdio.h>
#include <stdlib.h>
#include <time.h>
#include <mpi.h>

void init_mat(float *M, int N, float value){
    for (int i = 0; i < N; i++){
        for (int j = 0; j < N; j++){
            M[i*N + j] = value;
        }
    }
}

void matmul(float *A, float *B, float *C, int N, int rank, int nprocs) {
    for (int i = rank; i < N; i += nprocs)
        for (int j = 0; j < N; j++)
            for (int k = 0; k < N; k++)
                C[i * N + j] += A[i * N + k] * B[k * N + j];
}

int main(int argc, char **argv) {
    MPI_Init(&argc, &argv);
    int rank, nprocs;
    MPI_Comm_rank(MPI_COMM_WORLD, &rank);
    MPI_Comm_size(MPI_COMM_WORLD, &nprocs);
    if (argc !=2){
        printf("Usage: %s <matrix_size>\n", argv[0]);
        MPI_Finalize();
        return 1;
    }

    int N = atoi(argv[1]);
    if (N <= 0){
        printf("N must be positive\n");
        MPI_Finalize();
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
        MPI_Finalize();
        return 1;
    }
    init_mat(A, N, 1.0);
    init_mat(B, N, 1.0);
    init_mat(C, N, 0.0);

    MPI_Barrier(MPI_COMM_WORLD);
    clock_t t0 = clock();
    matmul(A, B, C, N, rank, nprocs);
    MPI_Barrier(MPI_COMM_WORLD);
    clock_t t1 = clock();
    float time = (float)(t1 - t0) / CLOCKS_PER_SEC;
    if (rank == 0){
        printf("Time taken: %f seconds\n", time);
    }
    free(A);
    free(B);
    free(C);
    MPI_Finalize();
    return 0;
}

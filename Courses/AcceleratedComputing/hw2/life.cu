/* CS 435/535 HW2 - CUDA Game of Life. Build: make (nvcc -O2) */

#include <cuda_runtime.h>
#include <stdlib.h>
#include <stdio.h>
#include <time.h>

#define WIDTH 60
#define HEIGHT 40
/* Part (2): block width/height when tiled mode is enabled */
#define TILE_SIZE 32

void fill_board(int *board, int width, int height) {
    int i;
    for (i = 0; i < width * height; i++)
        board[i] = rand() % 2;
}

void print_board(int *board, int width, int height) {
    int x, y;
    for (y = 0; y < height; y++) {
        for (x = 0; x < width; x++) {
            char c = board[y * width + x] ? '#' : ' ';
            printf("%c", c);
        }
        printf("\n");
    }
    printf("-----\n");
}

/* Part (1): one thread per cell; optional Part (3) __shared__ tile per block */
__global__ void step_kernel(int *current, int *next, int width, int height,
        int use_shmem) {
    extern __shared__ int tile[];
    const int offsets[8][2] = {{-1, 1}, {0, 1}, {1, 1},
        {-1, 0}, {1, 0},
        {-1, -1}, {0, -1}, {1, -1}};

    int x = blockIdx.x * blockDim.x + threadIdx.x;
    int y = blockIdx.y * blockDim.y + threadIdx.y;
    if (x >= width || y >= height)
        return;

    /* Part (3): cache this block's cells in shared memory */
    if (use_shmem) {
        tile[threadIdx.y * blockDim.x + threadIdx.x] = current[y * width + x];
        __syncthreads();
    }

    int bx = blockIdx.x * blockDim.x;
    int by = blockIdx.y * blockDim.y;
    int i, nx, ny, num_neighbors = 0;
    for (i = 0; i < 8; i++) {
        nx = (x + offsets[i][0] + width) % width;
        ny = (y + offsets[i][1] + height) % height;
        int neighbor = current[ny * width + nx];
        if (use_shmem && nx >= bx && nx < bx + (int)blockDim.x &&
                ny >= by && ny < by + (int)blockDim.y)
            neighbor = tile[(ny - by) * blockDim.x + (nx - bx)];
        if (neighbor)
            num_neighbors++;
    }

    int self = use_shmem ? tile[threadIdx.y * blockDim.x + threadIdx.x]
                         : current[y * width + x];
    next[y * width + x] = 0;
    if ((self && num_neighbors == 2) || num_neighbors == 3)
        next[y * width + x] = 1;
}

int main(int argc, const char *argv[]) {
    int width, height, iters, out, tiled, use_shared;
    int *current, *d_current, *d_next;
    int many = 0;

    if (argc < 3) {
        printf("usage: life <iterations> <print:0|1> [width height [tiled:0|1] [shared:0|1]]\n");
        exit(1);
    }
    iters = atoi(argv[1]);
    out = atoi(argv[2]);
    tiled = (argc >= 6) ? atoi(argv[5]) : 1;
    use_shared = (argc >= 7) ? atoi(argv[6]) : 0;
    if (argc >= 5) {
        width = atoi(argv[3]);
        height = atoi(argv[4]);
        printf("Running %d iterations at %d by %d pixels.\n", iters, width, height);
    } else {
        width = WIDTH;
        height = HEIGHT;
    }

    struct timespec delay = {0, 125000000};
    struct timespec remaining;

    size_t board_size = sizeof(int) * width * height;
    current = (int *)malloc(board_size);
    fill_board(current, width, height);

    cudaMalloc((void **)&d_current, board_size);
    cudaMalloc((void **)&d_next, board_size);
    cudaMemcpy(d_current, current, board_size, cudaMemcpyHostToDevice);

    /* Part (2): 16x16 blocks (untiled) or TILE_SIZE blocks (tiled) */
    dim3 block(tiled ? TILE_SIZE : 16, tiled ? TILE_SIZE : 16);
    dim3 grid((width + block.x - 1) / block.x,
            (height + block.y - 1) / block.y);

    clock_t bench_start = clock();
    while (many < iters) {
        many++;
        if (out == 1) {
            cudaMemcpy(current, d_current, board_size, cudaMemcpyDeviceToHost);
            print_board(current, width, height);
        }

        if (use_shared) {
            size_t smem = block.x * block.y * sizeof(int);
            step_kernel<<<grid, block, smem>>>(
                    d_current, d_next, width, height, use_shared);
        } else {
            step_kernel<<<grid, block>>>(
                    d_current, d_next, width, height, use_shared);
        }
        cudaDeviceSynchronize();

        int *tmp = d_current;
        d_current = d_next;
        d_next = tmp;

        if (out == 1)
            nanosleep(&delay, &remaining);
    }

    printf("Elapsed: %.6f s (%.3f ms/iter)\n",
            (double)(clock() - bench_start) / CLOCKS_PER_SEC,
            1000.0 * (double)(clock() - bench_start) / CLOCKS_PER_SEC / iters);

    cudaFree(d_current);
    cudaFree(d_next);
    free(current);
    return 0;
}

#ifndef VARGON_H
#define VARGON_H
#include <pthread.h>

typedef struct {
    int thread_id;
    double elapsed_time;
    int cracked_count;
    int failed_count;
    int total_hashes;

} thread_stats_t;

typedef struct {
    char *hash_file;
    char *password_file;
    char *output_file;
    int num_threads;
    int verbose;
    int nice_flag;
} options_t;

typedef struct {
    char **hashes;
    int hash_count;
    char **passwords;
    int password_count;
    int *cracked;
    FILE *out_fp;
    pthread_mutex_t mutex;
    int next_hash_idx;
    int next_password_idx;
} thread_data_t;
#endif

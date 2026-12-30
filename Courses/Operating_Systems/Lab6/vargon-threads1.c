#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <pthread.h>
#include <unistd.h>
#include <getopt.h>
#include <argon2.h>
#include "vargon.h"
#include <unistd.h>
#include <time.h>
#include <sys/stat.h>
#include <fcntl.h>
#include <sys/time.h>

// Print help message to stderr
static void print_help(void) {
    fprintf(stderr, "Usage: vargon [OPTIONS]\n");
    fprintf(stderr, "Required options:\n");
    fprintf(stderr, "  -H filename    Specify the name of the input file containing hashed passwords\n");
    fprintf(stderr,"  -P filename    Specify the name of the dictionary file with plain-text words\n");
    fprintf(stderr, "\nOptional options:\n");
    fprintf(stderr,"  -o filename    Specify the name of the output file (default: stdout)\n");
    fprintf(stderr, "  -t #          Specify the number of threads to use (default: 1)\n");
    fprintf(stderr,"  -v            Enable verbose processing\n");
    fprintf(stderr, "  -h            Print this help message\n");
    fprintf(stderr,"  -n            Apply nice() function to lower process priority\n");
}


// Count newlines in a string (each line is a word/hash)
static int count_words(char *string)
{
    int wc = 0;
    char *s = NULL;
    
    for (s = string; *s; s++) {
        if (*s == '\n') {
            wc++;
        }
    }
    return wc;
}

// Parse string into array of words (split by newlines)
static char **word_array(char *str, int wc)
{
    char **wa = NULL;
    char *word = NULL;
    int index = 0;
    
    wa = malloc(wc * sizeof(char *));
    if (wa == NULL) {
        return NULL;
    }
    
    word = strtok(str, "\n");
    while (word != NULL) {
        wa[index++] = word;  // Store pointer to each word in the array
        word = strtok(NULL, "\n");
    }
    return wa;
}

// Load file using fread (for hash file)
static char *load_file_fread(const char *filename, size_t *file_size)
{
    FILE *fp = NULL;
    struct stat st;
    char *str = NULL;
    size_t bytes_read = 0;
    
    if (stat(filename, &st) != 0) {
        return NULL;
    }
    
    *file_size = st.st_size;
    str = malloc(*file_size + 1);  // +1 for null terminator
    if (str == NULL) {
        return NULL;
    }
    
    fp = fopen(filename, "r");
    if (fp == NULL) {
        free(str);
        return NULL;
    }
    
    bytes_read = fread(str, 1, *file_size, fp);
    fclose(fp);
    
    if (bytes_read != *file_size) {
        free(str);
        return NULL;
    }
    
    str[*file_size] = '\0';  // Null terminate the string
    return str;
}

// Load file using read() syscall (for password file)
static char *load_file_read(const char *filename, size_t *file_size)
{
    struct stat st;
    char *str = NULL;
    int fd = -1;
    ssize_t bytes_read = 0;
    
    if (stat(filename, &st) != 0) {
        return NULL;
    }
    
    *file_size = st.st_size;
    str = malloc(*file_size + 1);
    if (str == NULL) {
        return NULL;
    }
    
    memset(str, 0, *file_size + 1);  // Zero out the buffer
    
    fd = open(filename, O_RDONLY);
    if (fd == -1) {
        free(str);
        return NULL;
    }
    
    bytes_read = read(fd, str, *file_size);
    close(fd);
    
    if (bytes_read != (ssize_t)*file_size) {
        free(str);
        return NULL;
    }
    
    return str;
}

// Worker thread function - tries to crack passwords using dynamic load balancing
static void *thread_worker(void *arg)
{
    thread_data_t *shared = (thread_data_t *)arg;
    int hash_idx = 0;
    int password_idx = 0;
    int result = 0;
    const argon2_type argon2_algo = Argon2_id;
    thread_stats_t *stats = NULL;
    struct timeval start_time;
    struct timeval end_time;
    int cracked = 0;
    int failed = 0;
    int total = 0;

    stats = malloc(sizeof(thread_stats_t));
    if (stats == NULL) {
        return NULL;
    }
    stats->cracked_count = 0;
    stats->failed_count = 0;
    stats->total_hashes = 0;
    gettimeofday(&start_time, NULL);  // Start timing this thread
    
    
    while (1) {
        pthread_mutex_lock(&shared->mutex);  // Lock to get next work item
        if (shared->next_hash_idx >= shared->hash_count) {
            pthread_mutex_unlock(&shared->mutex);
            break;  // No more work to do
        }
        hash_idx = shared->next_hash_idx;
        password_idx = shared->next_password_idx;
        shared->next_password_idx++;
        if (shared->next_password_idx >= shared->password_count) {
            shared->next_password_idx = 0;  // Wrap around to start of password list
            shared->next_hash_idx++;  // Move to next hash
        }
        pthread_mutex_unlock(&shared->mutex);  // Unlock before doing the work
        total++;  // Count every hash/password attempt
        if (shared->cracked[hash_idx]) {
            continue;  // Skip if this hash is already cracked
        }
        
        result = argon2_verify(shared->hashes[hash_idx], 
                               shared->passwords[password_idx],
                               strlen(shared->passwords[password_idx]),
                               argon2_algo);
        
        if (result == ARGON2_OK) {
            pthread_mutex_lock(&shared->mutex);  // Lock before updating shared state
            if (!shared->cracked[hash_idx]) {
                shared->cracked[hash_idx] = 1;
                cracked++;
                fprintf(shared->out_fp, "CRACKED: %s %s\n", 
                        shared->passwords[password_idx],
                        shared->hashes[hash_idx]);
            }
            pthread_mutex_unlock(&shared->mutex);
        }
    }
    
    gettimeofday(&end_time, NULL);
    stats->elapsed_time = (double)(end_time.tv_sec - start_time.tv_sec) + 
                          (double)(end_time.tv_usec - start_time.tv_usec) / 1000000.0;  // Calculate elapsed time in seconds
    stats->cracked_count = cracked;
    stats->failed_count = failed;
    stats->total_hashes = total;
    return stats;


}

int main(int argc, char *argv[]) {
    options_t opts = {0};
    int opt = 0;
    int num_hashes;
    int num_passwords;
    char *hash_str = NULL;
    char *password_str = NULL;
    char **hash_array = NULL;
    char **password_array = NULL;
    size_t hash_file_size = 0;
    size_t password_file_size = 0;
    FILE *out_fp = NULL;
    int j = 0;
    int *cracked = NULL;
    thread_data_t shared_data = {0};
    pthread_t *threads = NULL;
    int t = 0;
    thread_stats_t **thread_stats = NULL;

    
    opts.num_threads = 1;  // Default to single thread
    
    while ((opt = getopt(argc, argv, "H:P:o:t:vhn")) != -1) {  // Parse command line options
        switch (opt) {
            case 'H':
                opts.hash_file = optarg;
                break;
            case 'P':
                opts.password_file = optarg;
                break;
            case 'o':
                opts.output_file = optarg;
                break;
            case 't':
                opts.num_threads = atoi(optarg);
                break;
            case 'v':
                opts.verbose = 1;
                break;
            case 'h':
                print_help();
                return 0;
            case 'n':
                opts.nice_flag = 1;
                break;
        }
    }
    
    
    if (opts.hash_file == NULL) {
        fprintf(stderr, "Error: -H option is required\n");
        return 1;
    }
    if (opts.password_file == NULL) {
        fprintf(stderr, "Error: -P option is required\n");
        return 1;
    }
    hash_str = load_file_fread(opts.hash_file, &hash_file_size);  // Load hash file into memory
    if (hash_str == NULL) {
        fprintf(stderr, "Error: Could not load hash file\n");
        return 1;
    }

    num_hashes = count_words(hash_str);  // Count how many hashes we have

    password_str = load_file_read(opts.password_file, &password_file_size);  // Load password dictionary
    if (password_str == NULL) {
        fprintf(stderr, "Error: Could not load password file\n");
        free(hash_str);
        return 1;
    }

    num_passwords = count_words(password_str);  // Count how many passwords in dictionary

    hash_array = word_array(hash_str, num_hashes);  // Parse hashes into array
    if (hash_array == NULL) {
        fprintf(stderr, "Error: Could not parse hash file\n");
        free(hash_str);
        free(password_str);
        return 1;
    }

    password_array = word_array(password_str, num_passwords);  // Parse passwords into array
    if (password_array == NULL) {
        fprintf(stderr, "Error: Could not parse password file\n");
        free(hash_str);
        free(password_str);
        free(hash_array);
        return 1;
    }

    out_fp = stdout;  // Default output to stdout
    if (opts.output_file != NULL) {
        out_fp = fopen(opts.output_file, "w");  // Open output file if specified
        if (out_fp == NULL) {
            fprintf(stderr, "Error: Could not open output file\n");
            free(hash_str);
            free(password_str);
            free(hash_array);
            free(password_array);
            return 1;
        }
    }
    shared_data.hashes = hash_array;  // Set up shared data structure for threads
    shared_data.hash_count = num_hashes;
    shared_data.passwords = password_array;
    shared_data.password_count = num_passwords;
    shared_data.out_fp = out_fp;
    if (pthread_mutex_init(&shared_data.mutex, NULL) != 0) {  // Initialize mutex for thread synchronization
        fprintf(stderr, "Error: Could not initialize mutex\n");
        if (out_fp != stdout) {
            fclose(out_fp);
        }
        free(hash_str);
        free(password_str);
        free(hash_array);
        free(password_array);
        return 1;
    }
    shared_data.next_hash_idx = 0;  // Initialize work indices for dynamic load balancing
    shared_data.next_password_idx = 0;
    
    if (opts.nice_flag){
        nice(10);  // Lower process priority to be nice to the system
        fprintf(stderr, "Nice value set to 10\n");
    }
    
    if (opts.verbose) {
        fprintf(stderr, "Verbose mode enabled\n");
    }
    
    cracked = calloc(num_hashes, sizeof(int));  // Track which hashes have been cracked
    if (cracked == NULL) {
        fprintf(stderr, "Error: Could not allocate memory for cracked array\n");
        if (out_fp != stdout) {
            fclose(out_fp);
        }
        free(hash_str);
        free(password_str);
        free(hash_array);
        free(password_array);
        return 1;
    }
    shared_data.cracked = cracked;
    
    if (opts.num_threads > 1) {  // Multi-threaded mode
        threads = malloc(opts.num_threads * sizeof(pthread_t));  // Allocate thread handles
        if (threads == NULL) {
            fprintf(stderr, "Error: Could not allocate memory for threads\n");
            if (out_fp != stdout) {
                fclose(out_fp);
            }
            free(hash_str);
            free(password_str);
            free(hash_array);
            free(password_array);
            free(cracked);
            return 1;
        }
        
        thread_stats = malloc(opts.num_threads * sizeof(thread_stats_t *));  // Allocate array for thread statistics
        if (thread_stats == NULL) {
            fprintf(stderr, "Error: Could not allocate memory for thread stats\n");
            if (out_fp != stdout) {
                fclose(out_fp);
            }
            free(hash_str);
            free(password_str);
            free(hash_array);
            free(password_array);
            free(cracked);
            free(threads);
            return 1;
        }
        
        for (t = 0; t < opts.num_threads; t++) {
            if (pthread_create(&threads[t], NULL, thread_worker, &shared_data) != 0) {  // Create worker threads
                fprintf(stderr, "Error: Could not create thread %d\n", t);
                if (out_fp != stdout) {
                    fclose(out_fp);
                }
                free(hash_str);
                free(password_str);
                free(hash_array);
                free(password_array);
                free(cracked);
                free(threads);
                return 1;
            }
        }
        
        for (t = 0; t < opts.num_threads; t++) {
            pthread_join(threads[t], (void **)&thread_stats[t]);  // Wait for threads to finish and collect stats
        }
        free(threads);
    } else {  // Single-threaded mode
        thread_stats_t *single_stats = NULL;
        int single_failed = 0;
        single_stats = thread_worker(&shared_data);  // Run worker function directly
        if (single_stats != NULL) {
            fprintf(stderr, "thread:  %2d %8.2f sec  cracked: %6d    failed: %6d   total: %6d\n",0, 
                    single_stats->elapsed_time,
                    single_stats->cracked_count,
                    single_stats->failed_count,
                    single_stats->total_hashes);
            for (j = 0; j < num_hashes; j++) {
                if (!cracked[j]) {
                    single_failed++;  // Count uncracked hashes
                }
            }
            fprintf(stderr, "total:   %2d %8.2f sec  cracked: %6d    failed: %6d   total: %6d\n",
                    1, single_stats->elapsed_time, 
                    single_stats->cracked_count, single_failed, num_hashes);  // Print total stats for single thread
            free(single_stats);
        }
    }
    if (opts.num_threads > 1) {
        for (t = 0; t < opts.num_threads; t++) {
            if (thread_stats[t] != NULL) {
                fprintf(stderr, "thread:  %2d %8.2f sec  cracked: %6d    failed: %6d   total: %6d\n",
                        t, thread_stats[t]->elapsed_time,
                        thread_stats[t]->cracked_count,
                        thread_stats[t]->failed_count,
                        thread_stats[t]->total_hashes);  // Print per-thread statistics
            }
        }
    }

    if (opts.num_threads > 1 && thread_stats != NULL) {
        double total_time = 0.0;
        int total_cracked = 0;
        int total_failed = 0;
        int total_hashes = 0;
        
        for (t = 0; t < opts.num_threads; t++) {
            if (thread_stats[t] != NULL) {
                if (thread_stats[t]->elapsed_time > total_time) {
                    total_time = thread_stats[t]->elapsed_time;  // Total time is max of all thread times
                }
                total_cracked += thread_stats[t]->cracked_count;
                total_hashes += thread_stats[t]->total_hashes;
            }
        }
        
        total_failed = 0;
        for (j = 0; j < num_hashes; j++) {
            if (!cracked[j]) {
                total_failed++;  // Count all uncracked hashes
            }
        }
        
        fprintf(stderr, "total:   %2d %8.2f sec  cracked: %6d    failed: %6d   total: %6d\n",
                opts.num_threads, total_time, total_cracked, total_failed, total_hashes);  // Print aggregate statistics
    }

    if (opts.num_threads > 1 && thread_stats != NULL) {
        for (t = 0; t < opts.num_threads; t++) {
            free(thread_stats[t]);  // Free each thread's stats
        }
        free(thread_stats);
    }

    for (j = 0; j < num_hashes; j++) {
        if (!cracked[j]) {
            fprintf(out_fp, "*** FAILED\n%s\n", hash_array[j]);  // Output failed hashes
        }
    }
    
    if (out_fp != stdout) {
        fclose(out_fp);  // Close output file if we opened one
    }
    
    free(hash_str);  // Clean up all allocated memory
    free(password_str);
    free(hash_array);
    free(password_array);
    free(cracked);
    
    pthread_mutex_destroy(&shared_data.mutex);  // Destroy mutex
    
    return 0;
}


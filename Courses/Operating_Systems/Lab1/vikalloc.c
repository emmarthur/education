// R. Jesse Chaney
// rchaney@pdx.edu

#include "vikalloc.h"

// Returns the size of the structure, in bytes.
#define BLOCK_SIZE (sizeof(heap_block_t))

// Returns a pointer to the data within a block, as a void *.
#define BLOCK_DATA(__curr) (((void *) __curr) + (BLOCK_SIZE))

// Returns a pointer to the structure containing the data, as a pointer
// to the correct type.
#define DATA_BLOCK(__data) ((heap_block_t *) (__data - BLOCK_SIZE))

// Returns 0 (false) if the block is NOT free, else 1 (true).
#define IS_FREE(__curr) ((__curr -> size) == 0)

// A nice macro for formatting pointer values.
#define PTR "0x%07lx"
#define PTR_T PTR "\t" // just a tab

// Some variables that repesent (internally) global pointers to the
// list in the heap.
static heap_block_t *block_list_head = NULL;
static heap_block_t *block_list_tail = NULL;
//static void *suppress_unused_tail = (void*) &block_list_tail;
static void *low_water_mark = NULL;
static void *high_water_mark = NULL;
static void *original_break = NULL;




// only used in next-fit algorithm
// ******************************************************
// ******************************************************
// This is the variable you'll use to keep track of where the
// next_fit algorithm left off when searching through the linked
// list of heap_block_t sturctures.
// ******************************************************
// ******************************************************
static heap_block_t *next_fit = NULL;

static uint8_t is_verbose = FALSE;
static vikalloc_fit_algorithm_t fit_algorithm = FIRST_FIT;
//static vikalloc_fit_algorithm_t fit_algorithm = NEXT_FIT;
static FILE *vikalloc_log_stream = NULL;

// Some gcc magic to initialize the diagnostic stream at startup.
static void init_streams(void) __attribute__((constructor));

// This is the variable that hols the smallist amount of memory
// you should use when calling sbrk().
// When you call sbrk(), you must call with a multiple of this
// variable. The value of min_sbrk_size can be changed with a
// call to vikalloc_set_min().
static size_t min_sbrk_size = MIN_SBRK_SIZE;

// This allows all diagnostic messages to go to a file.
static void 
init_streams(void)
{
    // Don't change this.
    vikalloc_log_stream = stderr;
}

size_t
vikalloc_set_min(size_t size)
{
    // Don't change this.
    if (0 == size) {
        // just return the current value
        return min_sbrk_size;
    }
    if (size < (BLOCK_SIZE + BLOCK_SIZE)) {
        // In the event that it is set to something silly small.
        size = MAX(BLOCK_SIZE + BLOCK_SIZE, SILLY_SBRK_SIZE);
    }
    min_sbrk_size = size;

    return min_sbrk_size;
}

void 
vikalloc_set_algorithm(vikalloc_fit_algorithm_t algorithm)
{
    // Don't change this.
    fit_algorithm = algorithm;
    if (is_verbose) {
        switch (algorithm) {
        case FIRST_FIT:
            fprintf(vikalloc_log_stream, "** First fit selected\n");
            break;
        case BEST_FIT:
            fprintf(vikalloc_log_stream, "** Best fit selected\n");
            break;
        case WORST_FIT:
            fprintf(vikalloc_log_stream, "** Worst fit selected\n");
            break;
        case NEXT_FIT:
            fprintf(vikalloc_log_stream, "** Next fit selected\n");
            break;
        default:
            fprintf(vikalloc_log_stream, "** Algorithm not recognized %d\n"
                    , algorithm);
            fit_algorithm = FIRST_FIT;
            break;
        }
    }
}

void
vikalloc_set_verbose(uint8_t verbosity)
{
    // Don't change this.
    is_verbose = verbosity;
    if (is_verbose) {
        fprintf(vikalloc_log_stream, "Verbose enabled\n");
    }
}

void
vikalloc_set_log(FILE *stream)
{
    // Don't change this.
    vikalloc_log_stream = stream;
}

void *
vikalloc(size_t size)
{
    size_t raw;
    size_t new_request_size;
    void *new_region_start = NULL;
    heap_block_t *new_block = NULL;
    heap_block_t *curr = NULL;
    heap_block_t *new_free_block = NULL;
    (void) curr; // silence unused variable for now
    
    if (is_verbose) {
        fprintf(vikalloc_log_stream, ">> %d: %s entry: size = %lu\n"
                , __LINE__, __FUNCTION__, size);
    }

    if (0 == size) {
//#error This is toooooo easy.
//#error You are almost done.
        return NULL;
    }

//#error Lots and lots of stuff goes in here, like searching and splitting.
if (block_list_head == NULL) {
    size_t request_size = MAX(min_sbrk_size, size + BLOCK_SIZE);
    //(void) request_size; // temporary until we use sbrk()
    void *region_start = sbrk(request_size);
    heap_block_t *first = (heap_block_t *) region_start;

    if (original_break == NULL) {
        original_break = region_start;
    }
    //(void)first;
    if (region_start == (void*) -1) {
        errno = ENOMEM;
        return NULL;
    }
    // TODO: call sbrk(request_size), init first block, return data ptr
    low_water_mark = region_start;
    high_water_mark = region_start + request_size;
    first->capacity = request_size - BLOCK_SIZE;
    first->size = 0;
    first->prev = NULL;
    first->next = NULL;
    block_list_head = first;
    block_list_tail = first;
    //next_fit = first;
    first->size = size;
    //errno = ENOMEM;
    return BLOCK_DATA(first);
}
// Search existing blocks for first-fit
 curr = block_list_head;
 while (curr != NULL){
     if (is_verbose) {
         fprintf(vikalloc_log_stream, "Checking block: capacity=%lu, size=%lu\n", curr->capacity, curr->size);
    }
    if (IS_FREE(curr)  && curr->capacity >= size){
        if (is_verbose) {
            fprintf(vikalloc_log_stream, "Found free block: capacity=%lu, size=%lu\n", curr->capacity, curr->size);
        }
        if (curr->capacity >= size+BLOCK_SIZE+1){
            if (is_verbose) {
                fprintf(vikalloc_log_stream, "Splitting block: capacity=%lu, size=%lu\n", curr->capacity, size);
            } 
            new_free_block = (heap_block_t *)((char *)curr + BLOCK_SIZE + size);
            new_free_block->capacity = curr->capacity-size-BLOCK_SIZE;
            new_free_block->size = 0;
            new_free_block->prev = curr;
            new_free_block->next = curr->next;
            curr->capacity = size;
            curr->size = size;
            if (curr->next != NULL) {
                curr->next->prev = new_free_block;
            }
            curr->next = new_free_block;
            return BLOCK_DATA(curr);
        }
        else{
            curr->size = size;
            return BLOCK_DATA(curr);
        }

    }
     curr = curr->next;
}
//     errno = ENOMEM;
//     return NULL;
// No block found, create new block


raw = size + BLOCK_SIZE;
new_request_size = ((raw + min_sbrk_size - 1) / min_sbrk_size) * min_sbrk_size;
new_block = (heap_block_t *) new_region_start;
//size_t request_size = MAX(min_sbrk_size, size + BLOCK_SIZE);
new_region_start = sbrk(new_request_size);
if (new_region_start == (void *) -1) {
    errno = ENOMEM;
    return NULL;
}
// Create new block
new_block = (heap_block_t *)new_region_start;
new_block->capacity = new_request_size - BLOCK_SIZE;
new_block->size = size;
new_block->prev = block_list_tail;
new_block->next = NULL;
if (block_list_tail != NULL) {
    block_list_tail->next = new_block;
}
block_list_tail = new_block;
high_water_mark = (void *)((char *)high_water_mark + new_request_size);
return BLOCK_DATA(new_block);

    /*if (is_verbose) {
        fprintf(vikalloc_log_stream, "<< %d: %s exit: size = %lu\n", __LINE__, __FUNCTION__, size);
    }


//#error You need to return a pointer to the data, not a pointer to the structure
    errno = ENOMEM;
    return NULL; // Just a place holder.*/
}

void 
vikfree(void *ptr)
{
    
    heap_block_t *block = NULL;
    //heap_block_t *currblock = NULL;
//#error Remember, the user passes you a pointer to the data, NOT the structure.
    if (is_verbose) {
        if (ptr == NULL) {
            fprintf(vikalloc_log_stream, ">> %d: vikfree entry: ptr = (nil)\n", 
                    __LINE__);
        } else {
            fprintf(vikalloc_log_stream, ">> %d: vikfree entry: ptr = 0x%08lx\n", 
                    __LINE__, (unsigned long)((char*)ptr - (char*)low_water_mark));
        }
    }
    if (ptr == NULL) {
        return;
    }
    if (ptr < low_water_mark || ptr >= high_water_mark) return;

//#error Do something like
//#error            curr = SOME_COOL_MACRO(ptr);
//#error You should make sure that curr is not NULL before proceeding.
    block = DATA_BLOCK(ptr);
    block->size = 0;

    //Step 7 (Coalesce) //#error A lot of stuff goes on in here, like coalesce
    if (block->next != NULL && IS_FREE(block->next)){
        block->capacity += block->next->capacity + BLOCK_SIZE;
        block->next = block->next->next;
        if (block->next != NULL){
            block->next->prev = block;
        }
        if (block_list_tail == block->next){
            block_list_tail = block;
        }
       /*if (block_list_head == block){
            block_list_head = block->next;
        }*/
    }
    if (block->prev != NULL && IS_FREE(block->prev)){
        block->prev->capacity += block->capacity + BLOCK_SIZE;
        block->prev->next = block->next;
        if (block->next != NULL){
            block->next->prev = block->prev;
        }
        if (block_list_tail == block){
            block_list_tail = block->prev;
        }
    }
   /* if (block_list_tail == block){
        block_list_tail = block->prev;
    }*/
    

    if (IS_FREE(block)) {
        if (is_verbose) {
            fprintf(vikalloc_log_stream, "Block is already free: ptr = " PTR "\n"
                    , (long) (ptr - low_water_mark));
        }
        return;
    }



//#error Remember to return the pointer to the data, NOT the pointer to the structure
    if (is_verbose) {
        fprintf(vikalloc_log_stream, "<< %d: %s exit: ptr = %p\n", __LINE__, __FUNCTION__, ptr);
    }

    return;
}

///////////////

void 
vikalloc_reset(void)
{
    //void *original_break = sbrk(0);
    if (low_water_mark != NULL) {
        if (is_verbose) {
            fprintf(vikalloc_log_stream, "*** Resetting all vikalloc space ***\n");
        }
//#error You need to reset ALL the pointers and values back to initial values.
        block_list_head = NULL;
        block_list_tail = NULL;
        low_water_mark = NULL;
        high_water_mark = NULL;
        //next_fit = NULL;
        //fit_algorithm = FIRST_FIT;
        //vikalloc_log_stream = stderr;
        brk(original_break);
    }
}

void *
vikcalloc(size_t nmemb, size_t size)
{
    void *ptr = NULL;

//#error This is alomst tooooooo easy
    size_t total_size = nmemb * size;
    ptr = vikalloc(total_size);
    if (ptr != NULL){
        memset(ptr, 0, total_size);
    }

    return ptr;
}

void *
vikrealloc(void *ptr, size_t size)
{
    
    heap_block_t *curr = NULL;
    heap_block_t *block = NULL;
    void *new_ptr = NULL;
    size_t old_size = 0;
    (void) curr;
    if (is_verbose) {
        if (ptr == NULL) {
            fprintf(vikalloc_log_stream, ">> %d: vikrealloc entry: ptr = (nil), size = %lu\n", 
                    __LINE__, size);
        } else {
            fprintf(vikalloc_log_stream, ">> %d: vikrealloc entry: ptr = 0x%08lx, size = %lu\n", 
                    __LINE__, (unsigned long)((char*)ptr - (char*)low_water_mark), size);
        }
    }
    if (ptr == NULL){
        return vikalloc(size);
    }
//#error Remember, the user passes you a pointer to the data, NOT the structure.
//#error You need to return a pointer to data
    if (size == 0){
        vikfree(ptr);
        return NULL;
    }

    block = DATA_BLOCK(ptr);
    old_size = block->size;
    if (size == old_size){
        return ptr;
    }
    else if (size < old_size){
        block->size = size;
        return ptr;
    }
    else if (size <= block-> capacity){
        block->size = size;
        return ptr;
    }
    else{
        new_ptr = vikalloc(size);
        if (new_ptr == NULL){
            return NULL;
        }
        memcpy(new_ptr, ptr, old_size);
        vikfree(ptr);
        return new_ptr;
    }
    return ptr;

}

void *
vikstrdup(const char *s)
{
//#error Can you do this in one line? I was dared to and did.
    
    size_t len = 0;
    char *new_str = NULL;
    len = strlen(s);
    new_str = (char *)vikalloc(len + 1);
    if (is_verbose) {
        fprintf(vikalloc_log_stream, ">> %d: vikstrdup entry: s = \"%s\"\n", 
                __LINE__, s ? s : "(null)");
    }
    if (new_str == NULL){
        return NULL;
    }
    strcpy(new_str, s);

    return new_str; 
}

// This is unbelievably ugly.
#include "vikalloc_dump.c"

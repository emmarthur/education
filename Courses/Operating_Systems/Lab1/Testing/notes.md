Step: First allocation setup (tiny step)

- In vikalloc(), inside `if (block_list_head == NULL)`, we added:
  - `void *region_start = sbrk(request_size);`
  - `(void) region_start;` (temporary to avoid unused warning)

Why (first fit context):
- First-fit needs a list of blocks to scan. On the very first allocation, there are no blocks yet, so we must request an initial chunk from the OS to create the first block in the heap map. This call to `sbrk(request_size)` is the minimal first step to initialize heap space. Next steps will initialize the block header at `region_start` and then (later) scan from the head to find the first free block large enough for the request.

Notes on variables and heap bounds

- min_sbrk_size: allocator chunk size; each sbrk() must request at least this many bytes (can be set via `vikalloc_set_min`).
- size: user-requested payload size passed into `vikalloc(size)`.
- BLOCK_SIZE: bytes consumed by a block header (`sizeof(heap_block_t)`), placed immediately before user data.
- low_water_mark: start address of the currently managed heap region (after first successful sbrk).
- high_water_mark: end address (one-past-last byte) of that managed heap region.

Clarification: low/high water marks track the entire heap span we control, not a single block. The first block header will live at `low_water_mark`, with capacity `high_water_mark - low_water_mark - BLOCK_SIZE`. Additional blocks will be created/split within these bounds as we allocate and free.

Block initialization steps:
- `first->capacity = request_size - BLOCK_SIZE`: Set total available space for user data
- `first->size = 0`: Mark block as free (0 = free, >0 = allocated with X bytes of user data)
- `first->prev = NULL`: No previous block (this is the first)
- `first->next = NULL`: No next block (this is the only one)
- `block_list_head = first`: Point global head to this block (first-fit needs a starting point)
- `block_list_tail = first`: Point global tail to this block (it's both head and tail initially)

Block structure and memory layout:
- Every block has: Header (BLOCK_SIZE bytes) + User data (size bytes)
- Total block size = BLOCK_SIZE + size
- `first` pointer points to the left edge (start) of the entire block
- `BLOCK_DATA(first)` returns pointer to user data area (right after header)
- `size` field tracks user data bytes, not total block size
- `capacity` field tracks total space available for user data

Heap map interpretation:
- `blk size`: Total block size (from sbrk request)
- `capacity`: Available space for user data (blk size - BLOCK_SIZE)
- `size`: Actually used by user
- `excess`: Unused space in block (capacity - size)
- `status`: "in use" (allocated) or "free"

Making blocks free:
- Call `vikfree(ptr)` to free an allocated block
- Sets `block->size = 0` to mark as free
- Block becomes available for reuse in future allocations
- `vikalloc(0)` returns NULL, doesn't create free blocks

Compilation issues and fixes:
- C90 requires all variable declarations before executable code
- Use `(void) variable;` to silence unused variable warnings temporarily
- `block_list_tail` must be uncommented when used in code

First block and capacity clarification:
- The first block is a "giant rectangle" that spans the entire heap region
- `first->capacity = request_size - BLOCK_SIZE` creates one oversized block
- This block can hold much more user data than typically needed
- Later, splitting will break this giant block into smaller blocks as needed
- The first allocation creates a giant block with lots of unused space (excess)

Block capacity vs. heap bounds:
- `curr->capacity` = distance from end of header to end of that specific block
- NOT the distance to high_water_mark or end of heap
- Each block has its own capacity within its own boundaries
- `request_size` = total heap region size (high_water_mark - low_water_mark)

brk() function:
- `brk(addr)` sets the program break (end of heap) to the specified address
- Used to shrink the heap back to its original size
- `brk(low_water_mark)` shrinks heap back to where it started
- Unlike `sbrk()` which increments the break, `brk()` sets it to an absolute address
- Returns 0 on success, -1 on failure

vikalloc_reset() implementation:
- Need to reset heap back to original program break, not just to low_water_mark
- `base` (from test) = original program break before any allocations
- `low_water_mark` = start of our first allocation (after we called sbrk())
- Use `brk(original_break)` where `original_break = sbrk(0)` at reset time
- This ensures the heap is completely reset to its initial state

Lab progress:
- ✅ Step 2: Create initial heap structure (vikalloc for first allocation)
- ✅ Step 3: Implement vikalloc_reset() and deallocate all space
- 🔄 Step 4: Implement vikfree() to mark blocks as free

vikfree() implementation (Step 4):
- `DATA_BLOCK(ptr)` converts user's data pointer back to block pointer
- `block->size = 0` marks the block as free (0 = free, >0 = allocated)
- This allows the block to be reused in future allocations

Heap Extension Logic (Step 5):
When no existing block can satisfy a request, we extend the heap:

Variables:
- `raw = size + BLOCK_SIZE`: Total space needed (user data + block header)
- `new_request_size`: Rounded up to multiple of min_sbrk_size (2048 bytes)
- `new_region_start`: Pointer returned by sbrk() - start of new heap region
- `new_block`: Pointer to the new heap_block_t header in the new region

Step-by-step process:
1. `raw = size + BLOCK_SIZE`: Calculate total space needed
2. `new_request_size = ((raw + min_sbrk_size - 1) / min_sbrk_size) * min_sbrk_size`: 
   - Round up to nearest multiple of 2048 (min_sbrk_size)
   - Formula: (raw + 2047) / 2048 * 2048
   - Example: if raw=1000, result=2048; if raw=3000, result=4096
3. `new_region_start = sbrk(new_request_size)`: Request new memory from kernel
4. `new_block = (heap_block_t *)new_region_start`: Cast new memory to block header
5. `new_block->capacity = new_request_size - BLOCK_SIZE`: Set available user space
6. `new_block->size = size`: Set actual user data size
7. `new_block->prev = block_list_tail`: Link to previous block
8. `new_block->next = NULL`: Mark as last block
9. `block_list_tail->next = new_block`: Update previous block's next pointer
10. `block_list_tail = new_block`: Update global tail pointer
11. `high_water_mark = (void *)((char *)high_water_mark + new_request_size)`: Update heap bounds
12. `return BLOCK_DATA(new_block)`: Return pointer to user data area

This creates a new block at the end of the heap and links it into the doubly-linked list.

Static globals and mutability:
- `static` at file scope gives internal linkage and static storage duration
- It does not imply const; unless declared `const`, the variable is writable
- `high_water_mark`/`low_water_mark` are global pointers we maintain and update as the heap grows/shrinks

Why cast to char* when advancing pointers:
- Pointer arithmetic advances by `N * sizeof(*p)` bytes
- Casting to `char*` makes `sizeof(*p) == 1`, so adding N advances by exactly N bytes
- `void*` cannot participate in arithmetic; compute on `char*`, then cast back to `void*`

Block Splitting Logic (Step 6):
When we find a free block large enough for a request, we can split it into two blocks:

Split condition: `curr->capacity >= size + BLOCK_SIZE + 1`
- `size`: space for user data
- `BLOCK_SIZE`: space for new block header  
- `+ 1`: at least 1 byte of user data in the new block

Splitting process:
1. `new_block = (heap_block_t *)((char *)curr + BLOCK_SIZE + size)`: Calculate where new block header starts
2. `new_block->capacity = curr->capacity - size - BLOCK_SIZE`: Set remaining capacity
3. `new_block->size = 0`: Mark new block as free
4. `new_block->prev = curr`: Link new block back to current block
5. `new_block->next = curr->next`: New block points to whatever curr was pointing to
6. `curr->capacity = size`: Current block now has exact user size
7. `curr->size = size`: Mark current block as allocated
8. `curr->next = new_block`: Link current block to new block
9. `return BLOCK_DATA(curr)`: Return user data area of allocated block

Why return BLOCK_DATA(curr) not BLOCK_DATA(new_block):
- `curr` is the allocated block with exact user size
- `new_block` is the leftover free block for future allocations
- User gets the block they requested, not the leftover

Outer condition: `IS_FREE(curr) && curr->capacity >= size`
- `IS_FREE(curr)`: Block must be available for allocation
- `curr->capacity >= size`: Block must have enough space
- Both checks are needed in the search loop

Block Coalescing Logic (Step 7):
When we free a block, we check if we can merge it with adjacent free blocks:

Coalescing with next block:
1. `if (block->next != NULL && IS_FREE(block->next))`: Check if next block exists and is free
2. `block->capacity += block->next->capacity + BLOCK_SIZE`: Add next block's capacity plus its header
3. `block->next = block->next->next`: Skip over the next block in linked list
4. `if (block->next != NULL) { block->next->prev = block; }`: Update new next block's prev pointer

Coalescing with previous block:
1. `if (block->prev != NULL && IS_FREE(block->prev))`: Check if previous block exists and is free
2. `block->prev->capacity += block->capacity + BLOCK_SIZE`: Add our capacity plus our header to previous block
3. `block->prev->next = block->next`: Make previous block point to our next block
4. `if (block->next != NULL) { block->next->prev = block->prev; }`: Update next block's prev pointer

Update global pointers:
- `if (block_list_tail == block) { block_list_tail = block->prev; }`: Update tail if we merged with last block
- `if (block_list_head == block) { block_list_head = block->prev; }`: Update head if we merged with first block

This merges adjacent free blocks into larger free blocks, reducing fragmentation.

Coalescing pointer updates - reasoning process:
Initial approach: Tried to update both block_list_head and block_list_tail in all coalescing scenarios.

Key insight: "if the current free block is the head and we are merging it with block->next which is also free then block->next disappears forever but the block still remains so we don't need to update block_list_head in that block->next != NULL if statement right?"

Corrected understanding:
- When coalescing with next block: current block stays, next block disappears → no head update needed
- When coalescing with previous block: current block disappears, previous block stays → need to update head if current was head
- But if current block is head, then block->prev is NULL, so coalescing with previous block can't happen
- Therefore: block_list_head never needs updating in coalescing logic

Tail pointer updates needed:
- "even in the block->prev case we need to update because what if block = block_list_tail"
- When coalescing with next block: if next block was tail, current block becomes new tail
- When coalescing with previous block: if current block was tail, previous block becomes new tail

Final logic: Only update block_list_tail in both coalescing cases, never update block_list_head.

vikcalloc() implementation (Step 8):
vikcalloc() works like the standard C calloc() function but uses our custom allocator:

Function signature: `void *vikcalloc(size_t nmemb, size_t size)`
- `nmemb`: Number of elements to allocate
- `size`: Size of each element in bytes
- Returns: Pointer to zero-initialized memory, or NULL on failure

Implementation steps:
1. `size_t total_size = nmemb * size;`: Calculate total bytes needed
2. `ptr = vikalloc(total_size);`: Allocate memory using our allocator
3. `if (ptr != NULL) { memset(ptr, 0, total_size); }`: Zero-initialize the memory
4. `return ptr;`: Return pointer (NULL if failed, or pointer to zero-initialized memory)

Key difference from vikalloc(): The allocated memory is guaranteed to be zero-initialized.
This is a simple wrapper around vikalloc() with memory initialization using memset().

realloc() function explanation:
realloc(void *ptr, size_t size) is used to resize existing allocated memory.

What it does:
1. Takes an existing pointer (ptr) that was previously allocated with malloc(), calloc(), or realloc()
2. Changes the size of that memory block to size bytes
3. Returns a pointer to the resized memory (might be the same pointer or a new one)

Key behaviors:
Case 1: ptr is NULL - Acts exactly like malloc(size), allocates new memory
Case 2: size is 0 - Acts like free(ptr), frees the memory and returns NULL
Case 3: Normal resize:
- If new size ≤ current size: Usually returns the same pointer (memory is shrunk)
- If new size > current size: 
  * If there's space after the current block, it might extend in-place
  * If not, it allocates a new larger block, copies the old data, frees the old block, and returns the new pointer

Important: The data from the old block is preserved (up to the smaller of old/new size).
The pointer might change, so you need to use the returned value!

vikrealloc() implementation (Step 9):
vikrealloc() works like the standard C realloc() function but uses our custom allocator:

Function signature: `void *vikrealloc(void *ptr, size_t size)`
- `ptr`: Pointer to existing allocated memory (or NULL)
- `size`: New size in bytes
- Returns: Pointer to resized memory (might be same or different pointer)

Implementation cases:
1. `if (ptr == NULL)`: Act like vikalloc(size) - allocate new memory
2. `if (size == 0)`: Act like vikfree(ptr) - free memory and return NULL
3. `if (size == old_size)`: Return same pointer - no work needed (optimization)
4. `if (size < old_size)`: Shrink block - just update size field, return same pointer
5. `if (size <= block->capacity)`: Grow within existing capacity - update size field, return same pointer
6. `else`: Grow beyond capacity - allocate new block, copy data, free old block, return new pointer

memcpy() explanation:
- `memcpy(dest, src, count)` copies `count` bytes from `src` to `dest`
- We use `memcpy(new_ptr, ptr, old_size)` to copy the existing data
- We copy `old_size` bytes (not `size`) because:
  * `old_size` = amount of data that actually exists in the old block
  * `size` = new requested size (might be larger, so copying `size` bytes would read beyond the old block)
  * We only copy the data that actually exists, preserving the user's data

strdup() function explanation:
strdup() creates a duplicate of a string by allocating memory and copying the string.

What it does:
1. Takes a string (const char *s) as input
2. Calculates the length of the string using strlen()
3. Allocates memory for the string + 1 byte (for null terminator)
4. Copies the original string to the new memory using strcpy()
5. Returns a pointer to the new duplicated string

Key behaviors:
- If input string is NULL, returns NULL
- If memory allocation fails, returns NULL
- The returned string is an exact copy of the input string
- The caller is responsible for freeing the returned string

vikstrdup() implementation (Step 10):
vikstrdup() works like the standard C strdup() function but uses our custom allocator:

Function signature: `char *vikstrdup(const char *s)`
- `s`: Pointer to the string to duplicate (or NULL)
- Returns: Pointer to the duplicated string (or NULL if failed)

Implementation steps:
1. `if (s == NULL) return NULL;` - Handle NULL input
2. `len = strlen(s);` - Calculate string length
3. `new_str = (char *)vikalloc(len + 1);` - Allocate memory (string + null terminator)
4. `if (new_str == NULL) return NULL;` - Check for allocation failure
5. `strcpy(new_str, s);` - Copy the string to new memory
6. `return new_str;` - Return pointer to duplicated string

Test 29 results (strdup1):
The test successfully called vikstrdup() with different strings:
- `vikstrdup("")` - Empty string (1 byte allocated)
- `vikstrdup("a")` - Single character (2 bytes allocated)
- `vikstrdup("hello world")` - 11-character string (12 bytes allocated)
- `vikstrdup("goodbye world")` - 13-character string (14 bytes allocated)
- `vikstrdup("goodbye world")` - Same string again (14 bytes allocated)

All allocations worked correctly with proper block splitting and memory management.
No segmentation faults occurred, confirming the implementation is correct.

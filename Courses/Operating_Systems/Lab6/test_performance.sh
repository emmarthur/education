#!/bin/bash

# Performance testing script for vargon-threads
# This script tests different thread counts and collects timing data

# Base directory for test files
TEST_DIR="/u/rchaney/Classes/cs333/Labs/Lab3"

# Test file size (100, 250, 500, 1000)
# Change this to test different file sizes
FILE_SIZE="${1:-100}"

# Test configuration
HASH_FILE="$TEST_DIR/hashes-${FILE_SIZE}.txt"
PASSWORD_FILE="$TEST_DIR/passwords-${FILE_SIZE}.txt"
OUTPUT_DIR="test-results"

# Check if files exist
if [ ! -f "$HASH_FILE" ]; then
    echo "Error: Hash file not found: $HASH_FILE"
    exit 1
fi

if [ ! -f "$PASSWORD_FILE" ]; then
    echo "Error: Password file not found: $PASSWORD_FILE"
    exit 1
fi

# Create output directory
mkdir -p "$OUTPUT_DIR"

echo "Performance Testing for vargon-threads"
echo "======================================="
echo "Hash file: $HASH_FILE"
echo "Password file: $PASSWORD_FILE"
echo "File size: ${FILE_SIZE} hashes"
echo ""

# Determine thread counts based on file size
case "$FILE_SIZE" in
    100)
        THREAD_COUNTS="1 2 3 4"
        echo "Expected times (from instructions):"
        echo "  1 thread:  14.59 seconds"
        echo "  2 threads:  7.71 seconds"
        echo "  3 threads:  3.85 seconds"
        echo "  4 threads:  3.91 seconds"
        ;;
    250)
        THREAD_COUNTS="1 2 4 8 16"
        echo "Expected times (from instructions):"
        echo "  1 thread:  95.16 seconds"
        echo "  2 threads:  46.92 seconds"
        echo "  4 threads:  24.48 seconds"
        echo "  8 threads:  12.70 seconds"
        echo "  16 threads:  7.06 seconds"
        ;;
    500)
        THREAD_COUNTS="2 4 8 16"
        echo "Expected times (from instructions):"
        echo "  2 threads:  179.90 seconds"
        echo "  4 threads:  91.66 seconds"
        echo "  8 threads:  47.66 seconds"
        echo "  16 threads:  25.30 seconds"
        ;;
    1000)
        THREAD_COUNTS="4 8 16 32"
        echo "Expected times (from instructions):"
        echo "  4 threads:  364.85 seconds"
        echo "  8 threads:  188.59 seconds"
        echo "  16 threads:  97.72 seconds"
        echo "  32 threads:  59.16 seconds"
        ;;
    *)
        THREAD_COUNTS="1 2 4"
        echo "Note: No reference times available for file size $FILE_SIZE"
        ;;
esac

echo ""
echo "Starting tests..."
echo ""

# Test different thread counts
for threads in $THREAD_COUNTS; do
    echo "Testing with $threads thread(s)..."
    
    # Run the program and capture both stdout and stderr
    ./vargon -H "$HASH_FILE" -P "$PASSWORD_FILE" -t "$threads" \
        -o "$OUTPUT_DIR/cracked-p${FILE_SIZE}-t${threads}.out" \
        2> "$OUTPUT_DIR/cracked-p${FILE_SIZE}-t${threads}.err"
    
    # Extract the total time from stderr (the "total:" line)
    # Format: "total:    4     0.00 sec  cracked:      0    failed:    100   total:      0"
    total_time=$(grep "^total:" "$OUTPUT_DIR/cracked-p${FILE_SIZE}-t${threads}.err" | awk '{print $3}')
    
    if [ -n "$total_time" ]; then
        printf "Threads: %2d  |  Time: %6.2f seconds\n" "$threads" "$total_time"
    else
        echo "Warning: Could not extract time for $threads threads"
        echo "Check $OUTPUT_DIR/cracked-p${FILE_SIZE}-t${threads}.err for details"
    fi
    
    echo ""
done

echo "Test results saved in $OUTPUT_DIR/"
echo ""
echo "Usage: $0 [file_size]"
echo "  file_size: 100, 250, 500, or 1000 (default: 100)"
echo ""
echo "Note: Your times will vary based on system load."


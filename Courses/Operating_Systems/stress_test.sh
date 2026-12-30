#!/bin/bash

# Stress test script for run_test.bash
# This script tests various edge cases and scenarios

echo "=== Stress Testing run_test.bash ==="
echo ""

# Test 1: No arguments (should show help)
echo "Test 1: No arguments"
./run_test.bash
echo "Exit status: $?"
echo ""

# Test 2: Only -h
echo "Test 2: -h option"
./run_test.bash -h
echo "Exit status: $?"
echo ""

# Test 3: Invalid option
echo "Test 3: Invalid option (-x)"
./run_test.bash -x
echo "Exit status: $?"
echo ""

# Test 4: -b only (should use default END=10)
echo "Test 4: -b only"
./run_test.bash -b 5
echo "Exit status: $?"
echo ""

# Test 5: -e only (should use default BEGIN=1)
echo "Test 5: -e only"
./run_test.bash -e 5
echo "Exit status: $?"
echo ""

# Test 6: BEGIN > END (should show help and exit)
echo "Test 6: BEGIN > END"
./run_test.bash -b 10 -e 5
echo "Exit status: $?"
echo ""

# Test 7: BEGIN = END
echo "Test 7: BEGIN = END"
./run_test.bash -b 5 -e 5
echo "Exit status: $?"
echo ""

# Test 8: Negative values (should default to 1 and 10)
echo "Test 8: Negative values"
./run_test.bash -b -5 -e -3
echo "Exit status: $?"
echo ""

# Test 9: Zero values (should default to 1 and 10)
echo "Test 9: Zero values"
./run_test.bash -b 0 -e 0
echo "Exit status: $?"
echo ""

# Test 10: Large range
echo "Test 10: Large range (1-50)"
./run_test.bash -b 1 -e 50
echo "Exit status: $?"
echo ""

# Test 11: Verbose mode
echo "Test 11: Verbose mode"
./run_test.bash -v -b 1 -e 5
echo "Exit status: $?"
echo ""

# Test 12: Options in different order
echo "Test 12: Options in different order"
./run_test.bash -v -e 10 -b 5
echo "Exit status: $?"
echo ""

# Test 13: Multiple -b and -e (should use last values)
echo "Test 13: Multiple -b and -e"
./run_test.bash -b 1 -e 5 -b 3 -e 7
echo "Exit status: $?"
echo ""

# Test 14: Very small range
echo "Test 14: Very small range"
./run_test.bash -b 1 -e 1
echo "Exit status: $?"
echo ""

# Test 15: Missing argument for -b
echo "Test 15: Missing argument for -b"
./run_test.bash -b
echo "Exit status: $?"
echo ""

# Test 16: Missing argument for -e
echo "Test 16: Missing argument for -e"
./run_test.bash -e
echo "Exit status: $?"
echo ""

# Test 17: All options together
echo "Test 17: All options together"
./run_test.bash -h -b 5 -e 10 -v
echo "Exit status: $?"
echo ""

echo "=== Stress tests complete ==="


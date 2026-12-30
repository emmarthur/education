#!/bin/bash
# Shebang line: specifies that this script should be executed using bash

# if no command-line arguments were provided
if [ $# -eq 0 ]; then
    # Exit with code 1
    exit 1
fi

# if exactly one command-line argument was provided
if [ $# -eq 1 ]; then
    # Exit with code 2 
    exit 2
fi

#if exactly two command-line arguments were provided
if [ $# -eq 2 ]; then
    # Exit with code 0
    exit 0
fi

# If there were more than two arguments, exit with code 3
exit 3
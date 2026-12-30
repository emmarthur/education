#!/bin/bash
# Shebang line: specifies that this script should be executed using bash

# Call count_args.bash with all arguments passed to this script
# "$@" passes all arguments as separate quoted strings
./count_args.bash "$@"

# if the exit code of the count_args.bash script is 2
if [ $? -eq 2 ]; then
    # use the argument of this script as the upper limit for prime search
    upper=$1
else
    # If the exit code of count_args.bash is not 2, default upper limit to 100
    upper=100
fi

# Loop through numbers from 2 to the upper limit (seq generates the sequence)
for num in $(seq 2 $upper); do
    # Get the number of factors by using the factor command to get the factors and then counting the number of words in the output
    words=$(factor $num | wc -w)
    
    # if the number of factors is 2
    if [ $words -eq 2 ]; then
        # Print the number because it is a prime number
        echo $num
    fi
done
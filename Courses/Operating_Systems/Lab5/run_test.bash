#!/bin/bash
# Disable "Killed" and "Bus error" messages from timeout command
set +m

BEGIN=0
END=0
VERBOSE=0
OPTERR=0

show_help() {
    echo "./run_test.bash [-h] [-b <begin>] [-e <end>] [-v]"
    echo "Today's date is $(date)"
    exit 0
}


while getopts "hb:e:v" opt; do
    case $opt in
        h) 
            show_help
            ;;
        b)
            BEGIN=$OPTARG
            ;;
        e)
            END=$OPTARG
            ;;
        v) 
            VERBOSE=1
            ;;
        \?)
            show_help
            exit 1
            ;;
    esac
done


if [ $BEGIN -eq 0 ] && [ $END -eq 0 ]; then
    show_help
fi


if [ $END -eq 0 ] || [ $END -lt 1 ]; then
    END=10
fi


if [ $BEGIN -eq 0 ] || [ $BEGIN -lt 1 ]; then
    BEGIN=1
fi


if [ $BEGIN -gt $END ]; then
    show_help
    exit 1
fi


if [ $VERBOSE -eq 1 ]; then
    echo "Begin value = $BEGIN    End value = $END"
fi


for (( num=$BEGIN; num<=$END; num++ )); do
    { timeout -s SIGKILL 2 ./hydra $num > /dev/null 2>&1; } 2>/dev/null
    exit_status=$?
    if [ $exit_status -eq 124 ] || [ $exit_status -eq 137 ] || [ $exit_status -eq 135 ] || [ $exit_status -eq 139 ]; then
        exit_status=3  
    fi
    if [ $exit_status -eq 0 ]; then
        echo "    $num was successful"
    elif [ $VERBOSE -eq 1 ]; then
        echo "    $num returned $exit_status"
    fi
done
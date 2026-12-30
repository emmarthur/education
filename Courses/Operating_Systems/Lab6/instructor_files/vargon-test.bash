#!/bin/bash

PROG=./vargon-threads
#PROG="${PROG_OVERRIDE:-./vargon-threads}"

BE_NICE=-n
TOTAL_POINTS=0
#DATA_DIR=/disk/scratch/rchaney/Classes/cs333/Labs/Lab5
DATA_DIR=./
NICE_POINTS=4
NICE_POINTS_MINUS=2
LINE_POINTS=10
CRACKED_POINTS=20
ACCT_POINTS=11
FILE_HOST=babbage

CLEANUP=1
TEST_LEVEL=0

DIFF_OPTIONS="-w"

NOLEAKS="All heap blocks were freed -- no leaks are possible"

WARN_FILE=.WARN.err
TIME_LOG=.Time.log
d#TIME_LOG2=.Time.log2
TIME=/bin/time

Build()
{
    make clean
    make clean all

    if [ ! -x ${PROG} ]
    then
        echo "**** Program did not build. Exiting with 0 points. ****"
        echo "Consider using the -P prog_name command line parameter"
        exit 1
    fi
}

Links()
{
    ln -fs ~/Classes/cs532/Labs/Lab6/{hashes,passwords}*.txt .
    ln -fs ~/Classes/cs532/Labs/Lab6/cracked-*.* .
}

Test1()
{
    #HASHES="$1 $2"
    #shift 2
    
    HASHES="$1"
    shift

    THREADS=$*

    #echo ${HASHES}
    #echo ${THREADS}
    #exit 18

    for W in ${HASHES}
    do
        for T in ${THREADS}
        do
            local HASHES=${DATA_DIR}/hashes-${W}.txt
            local PASSWORDS=${DATA_DIR}/passwords-${W}.txt
            local OP=S-cracked-p${W}-t${T}.out
            local OP2=S-cracked-p${W}-t${T}.out2
            local ERR=S-cracked-p${W}-t${T}.err
            local TIME_FILE=S-cracked-p${W}-t${T}.time
            #echo "Running with ${W} hashes on ${T} threads"
            #${TIME} -o ${TIME_FILE} -f "\t%E min"
            #touch ${OP}
            ${PROG} -H ${HASHES} -P ${PASSWORDS} -t ${T} ${BE_NICE} -o ${OP} 2> ${ERR} > ${OP2} &

            local BG=$!
            echo "Started: threads = ${T}   ${HASHES}   ${PASSWORDS}   pid = ${BG}"
            local BEGINT=$(date +%s)
            #NICE_VAL=$(ps -efl | grep ${LOGNAME} | grep ${BG} | grep -v grep | awk '{print $8;}')
            local NICE_VAL=$(ps -efl | grep ${LOGNAME} | awk -v BG=${BG} '{if ( $4 == BG ) print $8;}')
            if [ -z "${NICE_VAL}" ]
            then
                echo -e "\t*** FAILED TO FIND PROCESS. PROBABLY A FAILURE IN YOUR getopt() ***"
                echo -e "\tSkipping the rest of this iteration."
                echo -e "\tThis was the command run\n\t\t${PROG} -H ${HASHES} -P ${PASSWORDS} -t ${T} ${BE_NICE} -o ${OP} 2> ${ERR} > /dev/null"
                echo -e "\t*** FAILED NICE CHECK. CHECK THE -n COMMAND LINE OPTION. hashes: ${H} threads ${T} ***"
                echo -e "FAILED nice check. hashes: ${H} threads ${T} ***" >> ${TIME_LOG}
                #echo -e "FAILED nice check. hashes: ${H} threads ${T} ***" >> ${TIME_LOG2}
                kill -s SIGINT ${BG}
                CLEANUP=0
                continue
            fi
            echo -e "\tpid = ${BG}  nice = ${NICE_VAL}"
            if [ ${NICE_VAL} -gt 0 ]
            then
                ((TOTAL_POINTS+=NICE_POINTS))
                echo -e "\tThanks for being nice. That is worth ${NICE_POINTS} points."
                echo -e "\t\tTOTAL_POINTS = ${TOTAL_POINTS}"
            else
                ((TOTAL_POINTS-=NICE_POINTS_MINUS))
                echo -e "\tWhat happened to being nice? You lost ${NICE_POINTS} points for that."
                echo -e "\t\tBeing naughty is not more fun than being nice."
                echo -e "\t\tTOTAL_POINTS = ${TOTAL_POINTS}"
            fi
            
            wait ${BG}

            #exit 1
            
            local ENDT=$(date +%s)
            local ET=$((ENDT - BEGINT))
            #ETM=$(echo "${ET} / 60.0" | bc -l)
            local ETM=$(echo ${ET} | awk '{printf "%.2f", $1 / 60;}')
            #echo -e "\tBack from ${BG}  et = ${ET} sec"
            echo -e "\tProcess done:  threads = ${T}   hash count = ${W}  et = ${ET} sec   ${ETM} min"

            if [ ! -f ${OP} ]
            then
                echo -e "\t*** FAILED TO CREATE OUTPUT FILE. CHECK THE -o COMMAND LINE OPTION. hashes: ${H} threads ${T} ***"
                echo -e "\t\toutput file: ${OP}   stdout file: ${OP2}"
                echo -e "\tSkipping the rest of this iteration."
                CLEANUP=0
                continue
            fi

            local CRACKED=$(wc -l < ${OP})
            if [ ${CRACKED} -eq ${W} ]
            then
                ((TOTAL_POINTS+=LINE_POINTS))
                echo -e "\tCracked password count matches expected:  threads = ${T}   password count = ${W}"
                echo -e "\t\tTOTAL_POINTS = ${TOTAL_POINTS}"
            else
                echo -e "\t*** CRACKED PASSWORD COUNT DOES NOT MATCH EXPECTED: ${CRACKED} != ${W} (expected)   threads = ${T}   password count = ${W}"
                echo -e "\tYou need to fix this before trying more tests."
                echo -e "\tSkipping the rest of this iteration."
                echo -e "\t\toutput file: ${OP}   stderr file: ${ERR}"
                echo -e "\tTry this (it should be ${W}: wc -l ${OP}"
                echo -e "FAILED hash count: hashes: ${W} threads: ${T}" >> ${TIME_LOG}
                #echo -e "FAILED hash count: hashes: ${W} threads: ${T}" >> ${TIME_LOG2}
                CLEANUP=0
                continue
            fi

            #exit 2
            
            #awk '{print $2;}' cracked_T${T}_W${W}.out | uniq | sort > cracked_T${T}_W${W}.cracked
            #awk -F ':' '{print $1;}' ${DATA_DIR}/key${W}.txt | sort | uniq > cracked_T${T}_W${W}.plain
            local JSORTED=cracked-p${W}-t${T}.out_sorted
            local SORTED=${OP}_sorted
            sort ${OP} | sed -e "s/CRACKED:/CRACKED/g" > ${SORTED}
            diff -q ${DIFF_OPTIONS} ${SORTED} ${JSORTED} > /dev/null 2> /dev/null

            #diff -q cracked_T${T}_W${W}.cracked cracked_T${T}_W${W}.plain > /dev/null 2> /dev/null
            local RDIFF=$?
            if [ ${RDIFF} -eq 0 ]
            then
                ((TOTAL_POINTS+=CRACKED_POINTS))
                echo -e "\tCracked passwords match."
                echo -e "\t\tTOTAL_POINTS = ${TOTAL_POINTS}"
                if [ ${ET} -lt 100 ]
                then
                    echo -e "\thashes: ${W}\tthreads: ${T}\tsec: ${ET}\t\tmin: ${ETM}" >> ${TIME_LOG}
                else
                    echo -e "\thashes: ${W}\tthreads: ${T}\tsec: ${ET}\tmin: ${ETM}" >> ${TIME_LOG}
                fi
                #cat ${TIME_FILE} >> ${TIME_LOG2}
            else
                echo -e "FAILED hash check: hashes: ${W} threads: ${T}" >> ${TIME_LOG}
                #echo -e "FAILED hash check: hashes: ${W} threads: ${T}" >> ${TIME_LOG2}
                echo -e "\t*** CRACKED PASSWORDS DO NOT MATCH!!! Try: diff ${DIFF_OPTIONS} ${SORTED} ${JSORTED}"
                diff -q ${DIFF_OPTIONS} ${SORTED} ${JSORTED} 2> /dev/null | head
                CLEANUP=0
            fi

            #exit 3

            JERR=${DATA_DIR}/cracked-p${W}-t${T}.err
            grep "^total" ${ERR} | awk '{$1=$2=$3=$4="" ; print $0;}' > ${ERR}_acct
            grep "^total" ${ERR} | awk '{$1=$2=$3=$4="" ; print $0;}' > ${JERR}_acct
            diff -q ${DIFF_OPTIONS} ${ERR}_acct ${DATA_DIR}/${JERR}_acct
            RDIFF=$?
            if [ ${RDIFF} -eq 0 ]
            then
                ((TOTAL_POINTS+=ACCT_POINTS))
                echo -e "\tAccounting match."
                echo -e "\t\tTOTAL_POINTS = ${TOTAL_POINTS}"
            else
                echo "FAILED Accounting"
                echo "  Try: diff ${DIFF_OPTIONS} ${ERR}_acct ${DATA_DIR}/${JERR}_acct"
                CLEANUP=0
            fi

            #exit 4
        done
        echo >> ${TIME_LOG}
    done
}

TestValgrind()
{
    T=3
    W=50
    
    local HASHES=${DATA_DIR}/hashes-${W}.txt
    local PASSWORDS=${DATA_DIR}/passwords-${W}.txt
    local OP=V-cracked-p${W}-t${T}.out
    local ERR=V-cracked-p${W}-t${T}.err
    local VALGRIND_OPTIONS="--leak-check=full --show-leak-kinds=all"

    # skipping being nice inside valgrind
    # 2> ${ERR} > /dev/null"
    VG_OPTS="-H ${HASHES} -P ${PASSWORDS} -t ${T} -o ${OP} "
    echo -e "\nChecking with valgrind.\n\tthreads = ${T}  hashes = ${W}"
    #touch ${OP}
    valgrind ${VALGRIND_OPTIONS} ${PROG} ${VG_OPTS} 2> ${ERR} > /dev/null
    local EXIT_VAL=$?

    if [ ${EXIT_VAL} -ne 0 ]
    then
        #((TOTAL_POINTS-=5))
        echo -e "\t*** VALGRIND WAS VERY UNHAPPY WITH YOUR PROGRAM! ***"
        #echo -e "\t\tTOTAL_POINTS = ${TOTAL_POINTS}"
        CLEANUP=0
    else
        #((TOTAL_POINTS+=5))
        echo -e "\tA happy valgrind means more points for you."
        echo -e "\t\tTOTAL_POINTS = ${TOTAL_POINTS}"
    fi

    cat ${ERR}
    LEAKS=$(grep "${NOLEAKS}" ${ERR} | wc -l)
    #echo "Leak count ${LEAKS}"
    if [ ${LEAKS} -eq 1 ]
    then
        #((TOTAL_POINTS+=5))
        #echo -e "\n\tNo leaks found. Excellent!!!"
        echo -e "\tNo leaks means more points for you."
        echo -e "\t\tTOTAL_POINTS = ${TOTAL_POINTS}"
    else
        OLD_POINTS=${TOTAL_POINTS}
        echo -e "\n\t*** LEAKS FOUND, A 20% deduction! ***"
        TOTAL_POINTS=$(echo "${TOTAL_POINTS} * 0.8" | bc -l)
        echo -e "\t\tTOTAL_POINTS = ${TOTAL_POINTS}  down from ${OLD_POINTS}"
        LEAKS_FOUND=1
        CLEANUP=0
    fi
}

while getopts "xChlP:t:" opt
do
    case ${opt} in
        P)
            PROG=./${OPTARG}
            echo -e "\tPROG set to ${PROG}"
            ;;
        t)
            TEST_LEVEL=${OPTARG}
            echo -e "\tTEST_LEVEL set to ${TEST_LEVEL}"
            ;;
        x)
            # If you really, really, REALLY want to watch what is going on.
            echo "*** Hang on for a wild ride. ***"
            set -x
            ;;
        C)
            # Skip removal of data files
            CLEANUP=0
            ;;
        h)
            echo "$0 [-h] [-P name] [-t #] [-C] [-x] [-l] "
            echo "  -h        Display this amazing help message"
            echo "  -P prog   Use a program name other than ${PROG}"
            echo "  -t #      Specify a test level (0 means all, 1 is lowest/smallest/quickest)"
            echo "  -C        Do not remove all the testing files"
            echo "  -x        Show LOTS and LOTS and LOTS of text about what is happening"
            echo "  -l        When used with -x, line numbers are prefixed to diagnostic output"
            exit 0
            ;;
        l)
            # only useful in combination with -x
            # preceed set -x information with line numbers
            PS4='Line ${LINENO}: '
            ;;
        \?)
            echo "Invalid option" >&2
            echo ""
            exit 1
            ;;
        :)
            echo "Option -$OPTARG requires an argument." >&2
            exit 1
            ;;
    esac
done

HOST=$(hostname -s)
if [ ${HOST} != ${FILE_HOST} ]
then
    echo "This script MUST be run on ${FILE_HOST}"
    exit 1
fi

BDATE=$(date)

> ${TIME_LOG}
#> ${TIME_LOG2}

Build
Links


echo -e "\n\n"

Test1 250 1 2 4

if [ ${TEST_LEVEL} -ne 0 -a ${TEST_LEVEL} -lt 2 ]
then
    echo "Only running test level 1"
    exit 0
fi
Test1 500 2 4 8

if [ ${TEST_LEVEL} -ne 0 -a ${TEST_LEVEL} -lt 3 ]
then
    echo "Only running test level 2"
    exit 0
fi
Test1 1000 8 16 32

if [ ${TEST_LEVEL} -ne 0 -a ${TEST_LEVEL} -lt 4 ]
then
    echo "Only running test level 3"
    exit 0
fi
TestValgrind

if [ -s ${WARN_FILE} ]
then
    OLD_POINTS=${TOTAL_POINTS}
    echo -e "\n*** YOU HAVE COMPILATION WARNINGS. A 20% DEDUCTION! ***"
    TOTAL_POINTS=$(echo "${TOTAL_POINTS} * 0.8" | bc -l)
    echo -e "\tTOTAL_POINTS = ${TOTAL_POINTS}  down from ${OLD_POINTS}"
    echo -e "*** Try rerunnng the Makefile test script. ***"
fi

echo -e "\n"
cat <<EOF
If the performance numbers don't show a reduction in time, it 
is a 40% deduction in points.
You should see an __approximate__ logrithmic reduction in time 
from 1-32 threads.

EOF

cat ${TIME_LOG}

echo "++++++++++++++++++++++++++++++++++++++++++++++++++++++++++++++++++++++++++++++"

echo "Output file: S-cracked-p500-t8.err"
cat S-cracked-p500-t8.err

if [ ${CLEANUP} -ne 0 ]
then
    rm -f S-* V-*
    rm -f cracked*.err_acct
fi

EDATE=$(date)

echo -e "\n"
echo "Test begun at     ${BDATE}"
echo "Test completed at ${EDATE}"
echo "TOTAL_POINTS = ${TOTAL_POINTS}"
echo -e "\n"

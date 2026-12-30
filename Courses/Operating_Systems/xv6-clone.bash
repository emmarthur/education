#!/bin/bash

#HOST=`hostname -s`
#if [ "${HOST}" != "ada" ]
#then
#    echo "This only works on ada"
#    exit
#fi

# this is the default directory from which files are copied
SRC="xv6-public"
DEST=""
IMMED=0

CLASS=cs410os
#CLASS=cs532
#CLASS=cs402    # not sure this works
# this is where i put all my xv6 files
JDIR=~rchaney/Classes/${CLASS}/xv6

# our emulator
# I'll need to change to be riscV pretty darn soon.
QEMU=qemu-system-i386

function show_help()
{
    BFILE=$(basename ${0})
    echo "${BFILE} -d dest_dir [-s src_dir] [-h]"
    echo "  -h             Show some, slightly, helpful messages and exit."
    echo ""
    echo "  -d dest_dir -> The name of the directroy into which the"
    echo "                 xv6 source tree will be cloned."
    echo "                 If the dest_dir already exists, you will be"
    echo "                 prompted to delete it."
    echo "                 There is no default value, you must supply a value."
    echo ""
    echo "  -s src_dir  -> The name of the existing xv6 source tree from"
    echo "                 which you are cloning."
    echo "                 The default cloned directory is ${JDIR}/${SRC}"
    echo ""
    echo "  -i          -> Immediate clone. Instead of using a directory from"
    echo "                    ${JDIR}"
    echo "                 use the exact directory identified with "
    echo "                     -s (such as a local dir)"
    echo "                     this is useful if you want a new directory in which"
    echo "                     to do some code tests without worry of messing something"
    echo "                     up or reuse some of your existing code"
    exit
}

FILE_HOST=babbage
HOST=$(hostname -s)
if [ ${HOST} != ${FILE_HOST} ]
then
    echo "This script MUST be run on ${FILE_HOST}"
    exit 1
fi

while getopts "hs:d:i" OPT
do
    case "${OPT}" in
        h)
            show_help
            ;;
        s)
            SRC=${OPTARG}
            ;;
        d)
            DEST=${OPTARG}
            ;;
        i)
            IMMED=1
            ;;
        *)
            echo "Unknown command line option ${OPTARG}"
            ;;
    esac
done

if [ -z "${DEST}" ]
then
    echo "You must provide a destination directory name with the -d <name> option"
    exit
fi

if [ ${IMMED} -eq 0 ]
then
    JSRC=${JDIR}/${SRC}
else
    JSRC=${SRC}
    pushd ${SRC}
    make clean > /dev/null 2> /dev/null
    popd
fi
if [ ! -d ${JSRC} ]
then
    echo "Source directory ${SRC} does not exist"
    exit
fi

if [ -d ${DEST} ]
then
    echo "Destination directory exists."
    read -p "  Remove it? (Y/N): " CONFIRM 

    if [[ ${CONFIRM} != [yY] ]]
    then
        echo "  Exiting without cloning"
        exit
    else
        rm -rf ${DEST}
    fi
fi

mkdir ${DEST}
UDEST=${PWD}/${DEST}

pushd $JSRC > /dev/null

for FILE in * .gdbinit.tmpl .gitignore
do
    #BFILE=$(basename ${FILE})
    if [ -L ${FILE} -a "${FILE}" == "${QEMU}" ]
    then
        #echo "ln -s ${JDIR}/bin/${QEMU} ${UDEST}/${QEMU}"
        #rm -f qemu-system-i386
        ln -s ~rchaney/Classes/${CLASS}/qemu/bin/qemu-system-i386 ${UDEST}/${QEMU}
        #ln -s ${JDIR}/bin/${QEMU} ${UDEST}/${QEMU}
        #ln -sf /disk/scratch/bin/qemu-system-i386 .
        #ln -sf /disk/scratch/bin/qemu-system-i386 ${UDEST}/.
    else
        if [ -d ${FILE} ]
        then
            continue
        fi
        if [ -r ${FILE} -a -f ${FILE} ]
        then
            cp ${FILE} ${UDEST}/${FILE}
        else
            echo "Cannot copy file ${FILE}"
        fi
        #echo "cp ${FILE} ${UDEST}/${FILE}"
    fi
done

if [ ! -e ${QEMU} ]
then
    ln -sf ~rchaney/Classes/${CLASS}/qemu/bin/qemu-system-i386 ${UDEST}/${QEMU}
fi

popd > /dev/null
cd ${DEST}
#ln -sf /disk/scratch/bin/qemu-system-i386 .

echo "$LOGNAME" >> ${UDEST}/.xv6_clone.txt
date >> ${UDEST}/.xv6_clone.txt

/usr/games/cowsay -f dragon "You are ready for your xv6 development..."
#echo "You are ready for your xv6 development..."

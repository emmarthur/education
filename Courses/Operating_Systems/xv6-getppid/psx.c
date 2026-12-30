#include "types.h"
#include "user.h"

int
main(int argc, char *argv[])
{
#ifdef PSX
	int psx(void) {
    		// your implementation
    		return 0;
	}
	psx();
#endif //PSX
	exit();
}

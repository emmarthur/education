class Solution:
    def minOperations(self, logs: List[str]) -> int:
        count = 0
        for i in range(len(logs)):
            if count == 0:
                if logs[i] in ["../","./"]:
                    pass
                else:
                    count += 1         
            else:
                if logs[i] == "../":
                    count-=1
                elif logs[i] == "./":
                    pass
                else:
                    count+=1
        return count


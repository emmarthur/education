class Solution:
    def minDeletionSize(self, strs: List[str]) -> int:
        count = 0
        cols = []
        for i in range(len(strs[0])):
            strand = ""
            for j in range(len(strs)):
                strand += strs[j][i]
            cols.append(strand)
        #print(cols)
        for col in cols:
            sort = sorted(col)
            if col != "".join(sort):
                count += 1
        return count
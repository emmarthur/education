class Solution:
    def minPartitions(self, n: str) -> int:
        fin = []
        for i in range(len(n)):
            fin.append(int(n[i]))
        return max(fin)
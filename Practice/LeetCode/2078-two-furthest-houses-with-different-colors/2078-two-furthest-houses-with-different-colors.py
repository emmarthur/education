class Solution:
    def maxDistance(self, colors: List[int]) -> int:
        dist = []
        for i in range(len(colors)):
            for j in range(len(colors[:i]+colors[i+1:])):
                if colors[i] != colors[j]:
                    dist.append(abs(i-j))
        return max(dist)
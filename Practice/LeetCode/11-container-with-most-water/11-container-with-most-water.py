class Solution:
    def maxArea(self, height: List[int]) -> int:
        i = 0
        j = len(height)-1
        fin = []
        while i < j:
            fin.append((j-i)*min(height[i],height[j]))
            if height[i] > height[j]:
                j-=1
            elif height[j] > height[i]:
                i+=1
            else:
                i+=1
                j-=1
        return max(fin) 
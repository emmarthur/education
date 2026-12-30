class Solution:
    def lastStoneWeight(self, stones: List[int]) -> int:
        s_stones = sorted(stones)
        while len(s_stones) > 1:
            if s_stones[-1] == s_stones[-2]:
                s_stones = sorted(s_stones[:len(s_stones)-2])
            else:
                s_stones = sorted(s_stones[:len(s_stones)-2] + [s_stones[-1]-s_stones[-2]])
        if s_stones:
            return s_stones[0]
        else:
            return 0
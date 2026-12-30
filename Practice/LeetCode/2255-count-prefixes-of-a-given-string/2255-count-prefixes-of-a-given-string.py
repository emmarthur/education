class Solution:
    def countPrefixes(self, words: List[str], s: str) -> int:
        total = 0
        for strand in words:
            if s.startswith(strand):
                total += 1
        return total
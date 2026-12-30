class Solution:
    def shortestToChar(self, s: str, c: str) -> List[int]:
        indices = []
        fin = []
        for k in range(len(s)):
            if s[k] == c:
                indices.append(k)
        for i in range(len(s)):
            lisy = []
            for index in indices:
                lisy.append(abs(index-i))
            fin.append(min(lisy))
        return fin
                
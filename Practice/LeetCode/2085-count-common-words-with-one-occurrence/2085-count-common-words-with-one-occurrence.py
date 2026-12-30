class Solution:
    def countWords(self, words1: List[str], words2: List[str]) -> int:
        dic1 = {}
        dic2 = {}
        for i in range(len(words1)):
            if words1[i] not in dic1:
                dic1[words1[i]] = 1
            else:
                dic1[words1[i]] += 1
        for j in range(len(words2)):
            if words2[j] not in dic2:
                dic2[words2[j]] = 1
            else:
                dic2[words2[j]] += 1
        fin = []
        for key in dic1:
            if key in dic2 and dic1[key] == 1 and dic2[key] == 1:
                fin.append(key)
        return len(fin)
        
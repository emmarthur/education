class Solution:
    def stringMatching(self, words: List[str]) -> List[str]:
        fin = []
        for word in words:
            for other in words:
                suby = False
                if other != word:
                    for i in range(len(other)):
                        if other[i:i+len(word)] == word:
                            suby = True
                if suby:
                    fin.append(word)
                    break
        return fin
                    
        
class Solution:
    def commonChars(self, words: List[str]) -> List[str]:
        wordic = []
        fin = []
        for word in words:
            dicy = {}
            for ch in word:
                if ch not in dicy:
                    dicy[ch] = 1
                else:
                    dicy[ch] += 1
            wordic.append(dicy)
        print(wordic)
        for key in wordic[0]:
            finy = True
            minp = wordic[0][key]
            for dic in wordic[1:]:
                finy = finy and (key in dic)
                if finy:
                    minp = min(minp,dic[key])
            if finy:
                fin = fin + [key]*minp
        return fin                
            
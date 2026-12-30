class Solution:
    def countCharacters(self, words: List[str], chars: str) -> int:
        chars_dic = {}
        tot = 0
        for char in chars:
            if char not in chars_dic:
                chars_dic[char] = 1
            else:
                chars_dic[char] += 1
        for word in words:
            word_dic = {}
            for char in word:
                if char not in word_dic:
                    word_dic[char] = 1
                else:
                    word_dic[char] += 1
            same = True
            for key in word_dic:
                same = same and (key in chars_dic) and (word_dic[key] <= chars_dic[key])
            if same:
                tot += len(word)
        return tot
                
class Solution:
    def numUniqueEmails(self, emails: List[str]) -> int:
        ebool = set()
        for strand in emails:
            stream = strand.split("@")
            f_str = ""
            for stray in stream[0]:
                if stray == ".":
                    f_str += ""
                elif stray == "+":
                    break
                else:
                    f_str += stray
            ebool.add(f_str+"@"+stream[1])
        return len(ebool)
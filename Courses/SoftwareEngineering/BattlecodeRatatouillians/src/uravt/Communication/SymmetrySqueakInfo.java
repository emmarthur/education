package uravt.Communication;

import static uravt.SymmetryManager.*;

public record SymmetrySqueakInfo(int symmetry) implements SqueakInfo{

    @Override
    public String toString() {
        return "SymmetrySqueakInfo{" +
                "symmetry=" + symmetry +
                '}';
    }
}

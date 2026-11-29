package online.entreprenly.platform.inventory.application.acl;

import online.entreprenly.platform.inventory.infrastructure.persistence.jpa.repositories.UnitLotPersistenceRepository;
import online.entreprenly.platform.inventory.infrastructure.persistence.jpa.repositories.WeightLotPersistenceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

@Service
public class StorefrontInventory {
    private final UnitLotPersistenceRepository units;
    private final WeightLotPersistenceRepository weights;

    public StorefrontInventory(UnitLotPersistenceRepository units, WeightLotPersistenceRepository weights) {
        this.units = units;
        this.weights = weights;
    }

    /** Locks and consumes FIFO lots inside the same transaction that records the sale. */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean deduct(String owner, List<Line> items) {
        var ordered = items.stream().sorted(Comparator.comparing(Line::productType).thenComparing(Line::productId)).toList();
        for (var item : ordered) {
            boolean deducted = switch (item.productType()) {
                case "unit" -> deductUnits(owner, item);
                case "weight" -> deductWeight(owner, item);
                default -> false;
            };
            if (!deducted) return false;
        }
        return true;
    }

    private boolean deductUnits(String owner, Line item) {
        var remaining = item.quantity();
        for (var lot : units.findByProductIdAndOwnerEmailOrderByEntryDateAscIdAsc(item.productId(), owner)) {
            int take = Math.min(remaining, Math.max(0, lot.getQuantity()));
            lot.setQuantity(lot.getQuantity() - take);
            remaining -= take;
            if (remaining == 0) return true;
        }
        return false;
    }

    private boolean deductWeight(String owner, Line item) {
        double remaining = item.quantity();
        for (var lot : weights.findByProductIdAndOwnerEmailOrderByEntryDateAscIdAsc(item.productId(), owner)) {
            double take = Math.min(remaining, Math.max(0, lot.getQuantityKg()));
            lot.setQuantityKg(lot.getQuantityKg() - take);
            remaining -= take;
            if (remaining <= 1e-9) return true;
        }
        return false;
    }

    public record Line(Long productId, String productType, int quantity) {}
}

package net.breezysmp.core.economy;

import java.util.Map;
import java.util.UUID;

public interface EconomyService {
    double getBalance(UUID playerId);
    boolean hasEarnedMoney(UUID playerId);
    boolean deposit(UUID playerId, double amount);
    boolean withdraw(UUID playerId, double amount);
    boolean transfer(UUID from, UUID to, double amount);
    Map<UUID, Double> topBalances(int limit);
    void save();
}

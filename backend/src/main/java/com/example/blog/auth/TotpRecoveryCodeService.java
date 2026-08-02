package com.example.blog.auth;

import com.example.blog.user.UserAccount;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TotpRecoveryCodeService {
    private static final int CODE_COUNT = 8;
    private final TotpRecoveryCodeRepository repository;
    private final SecureTokenCodec tokenCodec;

    public TotpRecoveryCodeService(TotpRecoveryCodeRepository repository, SecureTokenCodec tokenCodec) {
        this.repository = repository;
        this.tokenCodec = tokenCodec;
    }

    @Transactional
    public List<String> replaceCodes(UserAccount user) {
        repository.deleteByUserId(user.getId());
        List<String> rawCodes = new ArrayList<>();
        List<TotpRecoveryCode> entities = new ArrayList<>();
        for (int index = 0; index < CODE_COUNT; index++) {
            String rawCode = tokenCodec.generateRecoveryCode();
            TotpRecoveryCode entity = new TotpRecoveryCode();
            entity.setUser(user);
            entity.setCodeHash(tokenCodec.hash(tokenCodec.normalizeRecoveryCode(rawCode)));
            rawCodes.add(rawCode);
            entities.add(entity);
        }
        repository.saveAll(entities);
        return List.copyOf(rawCodes);
    }

    @Transactional
    public boolean consume(Long userId, String rawCode) {
        String normalized = tokenCodec.normalizeRecoveryCode(rawCode);
        if (!normalized.matches("[A-F0-9]{10}")) {
            return false;
        }
        return repository.findUnusedForUpdate(userId, tokenCodec.hash(normalized))
                .map(code -> {
                    code.markUsed();
                    return true;
                })
                .orElse(false);
    }

    @Transactional
    public void deleteCodes(Long userId) {
        repository.deleteByUserId(userId);
    }
}

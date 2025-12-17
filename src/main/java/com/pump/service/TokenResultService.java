package com.pump.service;

import com.pump.api.TokenResult;
import com.pump.api.TokenResultListener;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedDeque;

@Service
public class TokenResultService implements TokenResultListener {
    private final Deque<TokenResult> results = new ConcurrentLinkedDeque<>();
    private final int maxSize = 250;

    @Override
    public void onTokenResult(TokenResult result) {
        results.addFirst(result);
        while (results.size() > maxSize) {
            results.removeLast();
        }
    }

    public List<TokenResult> list() {
        return Collections.unmodifiableList(new ArrayList<>(results));
    }

    public void clear() {
        results.clear();
    }
}


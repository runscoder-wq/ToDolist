package com.printapp.questlist;

import static org.junit.Assert.*;

import org.junit.Test;

public class LockTest {
    @Test public void rightPasswordVerifies() {
        String s = Lock.newSalt();
        assertTrue(Lock.verify("pw", s, Lock.hash("pw", s)));
    }

    @Test public void wrongPasswordFails() {
        String s = Lock.newSalt();
        assertFalse(Lock.verify("nope", s, Lock.hash("pw", s)));
    }

    @Test public void sameSaltSameHash() {
        String s = Lock.newSalt();
        assertEquals(Lock.hash("pw", s), Lock.hash("pw", s));
    }

    @Test public void differentSaltsDifferentHash() {
        assertNotEquals(Lock.hash("pw", Lock.newSalt()), Lock.hash("pw", Lock.newSalt()));
    }

    @Test public void malformedInputsReturnFalse() {
        assertFalse(Lock.verify("pw", "!!not base64!!", "x"));
        assertFalse(Lock.verify(null, Lock.newSalt(), "x"));
        assertFalse(Lock.verify("pw", null, null));
    }
}

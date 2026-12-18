import unittest
from service import Budget, Protocol, PACKET_SIZE


class Tests(unittest.TestCase):
    def setUp(self):
        self.now = 1000
        self.protocol = Protocol(b's' * 32, lambda: self.now)

    def packet(self):
        token = self.protocol.issue()
        return token + bytes(PACKET_SIZE - len(token))

    def test_valid_echo_has_no_amplification(self):
        packet = self.packet()
        self.assertEqual(packet, self.protocol.echo(packet))

    def test_corrupted_signature_rejected(self):
        packet = bytearray(self.packet())
        packet[30] ^= 1
        self.assertIsNone(self.protocol.echo(bytes(packet)))

    def test_expired_and_clock_rollback_rejected(self):
        packet = self.packet()
        self.now += 62
        self.assertIsNone(self.protocol.echo(packet))
        self.now = 900
        self.assertIsNone(self.protocol.echo(packet))

    def test_wrong_lengths_rejected(self):
        for n in (0, 56, 127, 129, 65507):
            self.assertIsNone(self.protocol.echo(bytes(n)))

    def test_restart_invalidates_sessions(self):
        self.assertIsNone(Protocol(b'x' * 32, lambda: self.now).echo(self.packet()))

    def test_budget_is_bounded_and_resets(self):
        budget = Budget(2, lambda: self.now)
        self.assertTrue(budget.allow(2))
        self.assertFalse(budget.allow())
        self.now += 60
        self.assertTrue(budget.allow())
        self.assertFalse(budget.allow(-1))


if __name__ == '__main__':
    unittest.main()

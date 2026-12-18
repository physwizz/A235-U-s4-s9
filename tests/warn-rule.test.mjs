import test from 'node:test';
import assert from 'node:assert/strict';
import { parseRuleArg, ruleText } from '../zestest/parts/bot/moderation-shared.js';

const RULES = '📜 Group rules\n\n1️⃣ Respect every member.\n2️⃣ No ads or links.\n3️⃣ No spam.\n\nThe admin’s decision is final 🤝';

test('a leading number 1-100 is a rule number, the rest is the reason', () => {
    assert.deepEqual(parseRuleArg('3'), { n: 3, bad: false, rest: '' });
    assert.deepEqual(parseRuleArg('12 posted a link'), { n: 12, bad: false, rest: 'posted a link' });
    assert.deepEqual(parseRuleArg('#100'), { n: 100, bad: false, rest: '' });
    assert.deepEqual(parseRuleArg('spam'), { n: 0, bad: false, rest: 'spam' });
    assert.deepEqual(parseRuleArg('3rd time'), { n: 0, bad: false, rest: '3rd time' });
});

test('0 and 101-999 are refused, longer numbers stay reason text', () => {
    assert.equal(parseRuleArg('0').bad, true);
    assert.equal(parseRuleArg('101 x').bad, true);
    assert.equal(parseRuleArg('12345').bad, false);
});

test('finds the rule line in emoji-numbered, plain and Arabic-digit rules', () => {
    assert.deepEqual(ruleText(RULES, 2), { numbered: true, text: 'No ads or links.' });
    assert.deepEqual(ruleText(RULES, 9), { numbered: true, text: null });
    assert.equal(ruleText('1. a\n2) b\n3- c', 3).text, 'c');
    assert.equal(ruleText('١- احترم الجميع\n٢- ممنوع السبام', 2).text, 'ممنوع السبام');
    assert.equal(ruleText('🔟 ten', 10).text, 'ten');
    assert.deepEqual(ruleText('no numbers here', 1), { numbered: false, text: null });
});

/*
 * Copyright (c) 1987-2022 Angband contributors.
 *
 * This work is free software; you can redistribute it and/or modify it
 * under the terms of either:
 *
 * a) the GNU General Public License as published by the Free Software
 *    Foundation, version 2, or
 *
 * b) the Angband licence:
 *    This software may be copied and distributed for educational, research,
 *    and not for profit purposes provided that this copyright and statement
 *    are included in all such copies.  Other copyrights may also apply.
 *
 *    Java code and ANTLR4 grammars copyright (c) Rowan Crowther 2026
 */

// Generated from UIEntryBaseLexer.g4 by ANTLR 4.13.2
package uk.co.jackoftradesltd.frontend.ui.entrybase.antlr4.uientrybase;

import org.antlr.v4.runtime.*;
import org.antlr.v4.runtime.atn.ATN;
import org.antlr.v4.runtime.atn.ATNDeserializer;
import org.antlr.v4.runtime.atn.LexerATNSimulator;
import org.antlr.v4.runtime.atn.PredictionContextCache;
import org.antlr.v4.runtime.dfa.DFA;

@SuppressWarnings({"all", "warnings", "unchecked", "unused", "cast", "CheckReturnValue", "this-escape"})
public class UIEntryBaseLexer extends Lexer {
	static { RuntimeMetaData.checkVersion("4.13.2", RuntimeMetaData.VERSION); }

	protected static final DFA[] _decisionToDFA;
	protected static final PredictionContextCache _sharedContextCache =
		new PredictionContextCache();
	public static final int
		NAME=1, RENDERER=2, COMBINE=3, CATEGORY=4, FLAGS=5, DESC=6, INTEGER=7, 
		LCASE=8, COMMENT=9, INDENT=10, EOL=11, FLAG=12, OR=13, FLAG_EOL=14, STRING=15;
	public static final int
		FLAG_MODE=1, FREE_TEXT_MODE=2;
	public static String[] channelNames = {
		"DEFAULT_TOKEN_CHANNEL", "HIDDEN"
	};

	public static String[] modeNames = {
		"DEFAULT_MODE", "FLAG_MODE", "FREE_TEXT_MODE"
	};

	private static String[] makeRuleNames() {
		return new String[] {
			"NAME", "RENDERER", "COMBINE", "CATEGORY", "FLAGS", "DESC", "INTEGER", 
			"LCASE", "COMMENT", "NL", "NEWLINE", "INDENT", "EOL", "FLAG_BODY", "FLAG", 
			"OR", "FLAG_EOL", "STRING"
		};
	}
	public static final String[] ruleNames = makeRuleNames();

	private static String[] makeLiteralNames() {
		return new String[] {
			null, "'name:'", "'renderer:'", "'combine:'", "'category:'", "'flags:'", 
			"'desc:'"
		};
	}
	private static final String[] _LITERAL_NAMES = makeLiteralNames();
	private static String[] makeSymbolicNames() {
		return new String[] {
			null, "NAME", "RENDERER", "COMBINE", "CATEGORY", "FLAGS", "DESC", "INTEGER", 
			"LCASE", "COMMENT", "INDENT", "EOL", "FLAG", "OR", "FLAG_EOL", "STRING"
		};
	}
	private static final String[] _SYMBOLIC_NAMES = makeSymbolicNames();
	public static final Vocabulary VOCABULARY = new VocabularyImpl(_LITERAL_NAMES, _SYMBOLIC_NAMES);

	/**
	 * @deprecated Use {@link #VOCABULARY} instead.
	 */
	@Deprecated
	public static final String[] tokenNames;
	static {
		tokenNames = new String[_SYMBOLIC_NAMES.length];
		for (int i = 0; i < tokenNames.length; i++) {
			tokenNames[i] = VOCABULARY.getLiteralName(i);
			if (tokenNames[i] == null) {
				tokenNames[i] = VOCABULARY.getSymbolicName(i);
			}

			if (tokenNames[i] == null) {
				tokenNames[i] = "<INVALID>";
			}
		}
	}

	@Override
	@Deprecated
	public String[] getTokenNames() {
		return tokenNames;
	}

	@Override

	public Vocabulary getVocabulary() {
		return VOCABULARY;
	}


	public UIEntryBaseLexer(CharStream input) {
		super(input);
		_interp = new LexerATNSimulator(this,_ATN,_decisionToDFA,_sharedContextCache);
	}

	@Override
	public String getGrammarFileName() { return "UIEntryBaseLexer.g4"; }

	@Override
	public String[] getRuleNames() { return ruleNames; }

	@Override
	public String getSerializedATN() { return _serializedATN; }

	@Override
	public String[] getChannelNames() { return channelNames; }

	@Override
	public String[] getModeNames() { return modeNames; }

	@Override
	public ATN getATN() { return _ATN; }

	@Override
	public boolean sempred(RuleContext _localctx, int ruleIndex, int predIndex) {
		switch (ruleIndex) {
		case 11:
			return INDENT_sempred((RuleContext)_localctx, predIndex);
		}
		return true;
	}
	private boolean INDENT_sempred(RuleContext _localctx, int predIndex) {
		switch (predIndex) {
		case 0:
			return  getCharPositionInLine() == 0 ;
		}
		return true;
	}

	public static final String _serializedATN =
		"\u0004\u0000\u000f\u00c5\u0006\uffff\uffff\u0006\uffff\uffff\u0006\uffff"+
		"\uffff\u0002\u0000\u0007\u0000\u0002\u0001\u0007\u0001\u0002\u0002\u0007"+
		"\u0002\u0002\u0003\u0007\u0003\u0002\u0004\u0007\u0004\u0002\u0005\u0007"+
		"\u0005\u0002\u0006\u0007\u0006\u0002\u0007\u0007\u0007\u0002\b\u0007\b"+
		"\u0002\t\u0007\t\u0002\n\u0007\n\u0002\u000b\u0007\u000b\u0002\f\u0007"+
		"\f\u0002\r\u0007\r\u0002\u000e\u0007\u000e\u0002\u000f\u0007\u000f\u0002"+
		"\u0010\u0007\u0010\u0002\u0011\u0007\u0011\u0001\u0000\u0001\u0000\u0001"+
		"\u0000\u0001\u0000\u0001\u0000\u0001\u0000\u0001\u0001\u0001\u0001\u0001"+
		"\u0001\u0001\u0001\u0001\u0001\u0001\u0001\u0001\u0001\u0001\u0001\u0001"+
		"\u0001\u0001\u0001\u0001\u0002\u0001\u0002\u0001\u0002\u0001\u0002\u0001"+
		"\u0002\u0001\u0002\u0001\u0002\u0001\u0002\u0001\u0002\u0001\u0002\u0001"+
		"\u0002\u0001\u0003\u0001\u0003\u0001\u0003\u0001\u0003\u0001\u0003\u0001"+
		"\u0003\u0001\u0003\u0001\u0003\u0001\u0003\u0001\u0003\u0001\u0003\u0001"+
		"\u0003\u0001\u0004\u0001\u0004\u0001\u0004\u0001\u0004\u0001\u0004\u0001"+
		"\u0004\u0001\u0004\u0001\u0004\u0001\u0004\u0001\u0005\u0001\u0005\u0001"+
		"\u0005\u0001\u0005\u0001\u0005\u0001\u0005\u0001\u0005\u0001\u0005\u0001"+
		"\u0006\u0003\u0006a\b\u0006\u0001\u0006\u0004\u0006d\b\u0006\u000b\u0006"+
		"\f\u0006e\u0001\u0007\u0004\u0007i\b\u0007\u000b\u0007\f\u0007j\u0001"+
		"\b\u0001\b\u0005\bo\b\b\n\b\f\br\t\b\u0001\b\u0001\b\u0003\bv\b\b\u0001"+
		"\b\u0001\b\u0001\t\u0005\t{\b\t\n\t\f\t~\t\t\u0001\t\u0004\t\u0081\b\t"+
		"\u000b\t\f\t\u0082\u0001\t\u0003\t\u0086\b\t\u0001\t\u0003\t\u0089\b\t"+
		"\u0001\t\u0004\t\u008c\b\t\u000b\t\f\t\u008d\u0001\t\u0003\t\u0091\b\t"+
		"\u0001\n\u0004\n\u0094\b\n\u000b\n\f\n\u0095\u0001\n\u0003\n\u0099\b\n"+
		"\u0001\n\u0003\n\u009c\b\n\u0001\u000b\u0001\u000b\u0004\u000b\u00a0\b"+
		"\u000b\u000b\u000b\f\u000b\u00a1\u0001\u000b\u0001\u000b\u0001\f\u0001"+
		"\f\u0001\f\u0001\f\u0001\r\u0001\r\u0005\r\u00ac\b\r\n\r\f\r\u00af\t\r"+
		"\u0001\u000e\u0001\u000e\u0001\u000f\u0003\u000f\u00b4\b\u000f\u0001\u000f"+
		"\u0001\u000f\u0003\u000f\u00b8\b\u000f\u0001\u0010\u0001\u0010\u0001\u0010"+
		"\u0001\u0010\u0001\u0010\u0001\u0011\u0004\u0011\u00c0\b\u0011\u000b\u0011"+
		"\f\u0011\u00c1\u0001\u0011\u0001\u0011\u0000\u0000\u0012\u0003\u0001\u0005"+
		"\u0002\u0007\u0003\t\u0004\u000b\u0005\r\u0006\u000f\u0007\u0011\b\u0013"+
		"\t\u0015\u0000\u0017\u0000\u0019\n\u001b\u000b\u001d\u0000\u001f\f!\r"+
		"#\u000e%\u000f\u0003\u0000\u0001\u0002\u0004\u0003\u000009__az\u0002\u0000"+
		"\n\n\r\r\u0002\u0000\t\t  \u0003\u000009AZ__\u00d2\u0000\u0003\u0001\u0000"+
		"\u0000\u0000\u0000\u0005\u0001\u0000\u0000\u0000\u0000\u0007\u0001\u0000"+
		"\u0000\u0000\u0000\t\u0001\u0000\u0000\u0000\u0000\u000b\u0001\u0000\u0000"+
		"\u0000\u0000\r\u0001\u0000\u0000\u0000\u0000\u000f\u0001\u0000\u0000\u0000"+
		"\u0000\u0011\u0001\u0000\u0000\u0000\u0000\u0013\u0001\u0000\u0000\u0000"+
		"\u0000\u0019\u0001\u0000\u0000\u0000\u0000\u001b\u0001\u0000\u0000\u0000"+
		"\u0001\u001f\u0001\u0000\u0000\u0000\u0001!\u0001\u0000\u0000\u0000\u0001"+
		"#\u0001\u0000\u0000\u0000\u0002%\u0001\u0000\u0000\u0000\u0003\'\u0001"+
		"\u0000\u0000\u0000\u0005-\u0001\u0000\u0000\u0000\u00077\u0001\u0000\u0000"+
		"\u0000\tB\u0001\u0000\u0000\u0000\u000bN\u0001\u0000\u0000\u0000\rW\u0001"+
		"\u0000\u0000\u0000\u000f`\u0001\u0000\u0000\u0000\u0011h\u0001\u0000\u0000"+
		"\u0000\u0013l\u0001\u0000\u0000\u0000\u0015\u0090\u0001\u0000\u0000\u0000"+
		"\u0017\u009b\u0001\u0000\u0000\u0000\u0019\u009d\u0001\u0000\u0000\u0000"+
		"\u001b\u00a5\u0001\u0000\u0000\u0000\u001d\u00a9\u0001\u0000\u0000\u0000"+
		"\u001f\u00b0\u0001\u0000\u0000\u0000!\u00b3\u0001\u0000\u0000\u0000#\u00b9"+
		"\u0001\u0000\u0000\u0000%\u00bf\u0001\u0000\u0000\u0000\'(\u0005n\u0000"+
		"\u0000()\u0005a\u0000\u0000)*\u0005m\u0000\u0000*+\u0005e\u0000\u0000"+
		"+,\u0005:\u0000\u0000,\u0004\u0001\u0000\u0000\u0000-.\u0005r\u0000\u0000"+
		"./\u0005e\u0000\u0000/0\u0005n\u0000\u000001\u0005d\u0000\u000012\u0005"+
		"e\u0000\u000023\u0005r\u0000\u000034\u0005e\u0000\u000045\u0005r\u0000"+
		"\u000056\u0005:\u0000\u00006\u0006\u0001\u0000\u0000\u000078\u0005c\u0000"+
		"\u000089\u0005o\u0000\u00009:\u0005m\u0000\u0000:;\u0005b\u0000\u0000"+
		";<\u0005i\u0000\u0000<=\u0005n\u0000\u0000=>\u0005e\u0000\u0000>?\u0005"+
		":\u0000\u0000?@\u0001\u0000\u0000\u0000@A\u0006\u0002\u0000\u0000A\b\u0001"+
		"\u0000\u0000\u0000BC\u0005c\u0000\u0000CD\u0005a\u0000\u0000DE\u0005t"+
		"\u0000\u0000EF\u0005e\u0000\u0000FG\u0005g\u0000\u0000GH\u0005o\u0000"+
		"\u0000HI\u0005r\u0000\u0000IJ\u0005y\u0000\u0000JK\u0005:\u0000\u0000"+
		"KL\u0001\u0000\u0000\u0000LM\u0006\u0003\u0001\u0000M\n\u0001\u0000\u0000"+
		"\u0000NO\u0005f\u0000\u0000OP\u0005l\u0000\u0000PQ\u0005a\u0000\u0000"+
		"QR\u0005g\u0000\u0000RS\u0005s\u0000\u0000ST\u0005:\u0000\u0000TU\u0001"+
		"\u0000\u0000\u0000UV\u0006\u0004\u0000\u0000V\f\u0001\u0000\u0000\u0000"+
		"WX\u0005d\u0000\u0000XY\u0005e\u0000\u0000YZ\u0005s\u0000\u0000Z[\u0005"+
		"c\u0000\u0000[\\\u0005:\u0000\u0000\\]\u0001\u0000\u0000\u0000]^\u0006"+
		"\u0005\u0001\u0000^\u000e\u0001\u0000\u0000\u0000_a\u0005-\u0000\u0000"+
		"`_\u0001\u0000\u0000\u0000`a\u0001\u0000\u0000\u0000ac\u0001\u0000\u0000"+
		"\u0000bd\u000209\u0000cb\u0001\u0000\u0000\u0000de\u0001\u0000\u0000\u0000"+
		"ec\u0001\u0000\u0000\u0000ef\u0001\u0000\u0000\u0000f\u0010\u0001\u0000"+
		"\u0000\u0000gi\u0007\u0000\u0000\u0000hg\u0001\u0000\u0000\u0000ij\u0001"+
		"\u0000\u0000\u0000jh\u0001\u0000\u0000\u0000jk\u0001\u0000\u0000\u0000"+
		"k\u0012\u0001\u0000\u0000\u0000lp\u0005#\u0000\u0000mo\b\u0001\u0000\u0000"+
		"nm\u0001\u0000\u0000\u0000or\u0001\u0000\u0000\u0000pn\u0001\u0000\u0000"+
		"\u0000pq\u0001\u0000\u0000\u0000qu\u0001\u0000\u0000\u0000rp\u0001\u0000"+
		"\u0000\u0000sv\u0003\u0015\t\u0000tv\u0005\u0000\u0000\u0001us\u0001\u0000"+
		"\u0000\u0000ut\u0001\u0000\u0000\u0000vw\u0001\u0000\u0000\u0000wx\u0006"+
		"\b\u0002\u0000x\u0014\u0001\u0000\u0000\u0000y{\u0007\u0002\u0000\u0000"+
		"zy\u0001\u0000\u0000\u0000{~\u0001\u0000\u0000\u0000|z\u0001\u0000\u0000"+
		"\u0000|}\u0001\u0000\u0000\u0000}\u0088\u0001\u0000\u0000\u0000~|\u0001"+
		"\u0000\u0000\u0000\u007f\u0081\u0005\r\u0000\u0000\u0080\u007f\u0001\u0000"+
		"\u0000\u0000\u0081\u0082\u0001\u0000\u0000\u0000\u0082\u0080\u0001\u0000"+
		"\u0000\u0000\u0082\u0083\u0001\u0000\u0000\u0000\u0083\u0085\u0001\u0000"+
		"\u0000\u0000\u0084\u0086\u0005\n\u0000\u0000\u0085\u0084\u0001\u0000\u0000"+
		"\u0000\u0085\u0086\u0001\u0000\u0000\u0000\u0086\u0089\u0001\u0000\u0000"+
		"\u0000\u0087\u0089\u0005\n\u0000\u0000\u0088\u0080\u0001\u0000\u0000\u0000"+
		"\u0088\u0087\u0001\u0000\u0000\u0000\u0089\u0091\u0001\u0000\u0000\u0000"+
		"\u008a\u008c\u0007\u0002\u0000\u0000\u008b\u008a\u0001\u0000\u0000\u0000"+
		"\u008c\u008d\u0001\u0000\u0000\u0000\u008d\u008b\u0001\u0000\u0000\u0000"+
		"\u008d\u008e\u0001\u0000\u0000\u0000\u008e\u008f\u0001\u0000\u0000\u0000"+
		"\u008f\u0091\u0005\u0000\u0000\u0001\u0090|\u0001\u0000\u0000\u0000\u0090"+
		"\u008b\u0001\u0000\u0000\u0000\u0091\u0016\u0001\u0000\u0000\u0000\u0092"+
		"\u0094\u0005\r\u0000\u0000\u0093\u0092\u0001\u0000\u0000\u0000\u0094\u0095"+
		"\u0001\u0000\u0000\u0000\u0095\u0093\u0001\u0000\u0000\u0000\u0095\u0096"+
		"\u0001\u0000\u0000\u0000\u0096\u0098\u0001\u0000\u0000\u0000\u0097\u0099"+
		"\u0005\n\u0000\u0000\u0098\u0097\u0001\u0000\u0000\u0000\u0098\u0099\u0001"+
		"\u0000\u0000\u0000\u0099\u009c\u0001\u0000\u0000\u0000\u009a\u009c\u0005"+
		"\n\u0000\u0000\u009b\u0093\u0001\u0000\u0000\u0000\u009b\u009a\u0001\u0000"+
		"\u0000\u0000\u009c\u0018\u0001\u0000\u0000\u0000\u009d\u009f\u0004\u000b"+
		"\u0000\u0000\u009e\u00a0\u0007\u0002\u0000\u0000\u009f\u009e\u0001\u0000"+
		"\u0000\u0000\u00a0\u00a1\u0001\u0000\u0000\u0000\u00a1\u009f\u0001\u0000"+
		"\u0000\u0000\u00a1\u00a2\u0001\u0000\u0000\u0000\u00a2\u00a3\u0001\u0000"+
		"\u0000\u0000\u00a3\u00a4\u0006\u000b\u0002\u0000\u00a4\u001a\u0001\u0000"+
		"\u0000\u0000\u00a5\u00a6\u0003\u0015\t\u0000\u00a6\u00a7\u0001\u0000\u0000"+
		"\u0000\u00a7\u00a8\u0006\f\u0002\u0000\u00a8\u001c\u0001\u0000\u0000\u0000"+
		"\u00a9\u00ad\u0002AZ\u0000\u00aa\u00ac\u0007\u0003\u0000\u0000\u00ab\u00aa"+
		"\u0001\u0000\u0000\u0000\u00ac\u00af\u0001\u0000\u0000\u0000\u00ad\u00ab"+
		"\u0001\u0000\u0000\u0000\u00ad\u00ae\u0001\u0000\u0000\u0000\u00ae\u001e"+
		"\u0001\u0000\u0000\u0000\u00af\u00ad\u0001\u0000\u0000\u0000\u00b0\u00b1"+
		"\u0003\u001d\r\u0000\u00b1 \u0001\u0000\u0000\u0000\u00b2\u00b4\u0005"+
		" \u0000\u0000\u00b3\u00b2\u0001\u0000\u0000\u0000\u00b3\u00b4\u0001\u0000"+
		"\u0000\u0000\u00b4\u00b5\u0001\u0000\u0000\u0000\u00b5\u00b7\u0005|\u0000"+
		"\u0000\u00b6\u00b8\u0005 \u0000\u0000\u00b7\u00b6\u0001\u0000\u0000\u0000"+
		"\u00b7\u00b8\u0001\u0000\u0000\u0000\u00b8\"\u0001\u0000\u0000\u0000\u00b9"+
		"\u00ba\u0003\u0015\t\u0000\u00ba\u00bb\u0001\u0000\u0000\u0000\u00bb\u00bc"+
		"\u0006\u0010\u0002\u0000\u00bc\u00bd\u0006\u0010\u0003\u0000\u00bd$\u0001"+
		"\u0000\u0000\u0000\u00be\u00c0\b\u0001\u0000\u0000\u00bf\u00be\u0001\u0000"+
		"\u0000\u0000\u00c0\u00c1\u0001\u0000\u0000\u0000\u00c1\u00bf\u0001\u0000"+
		"\u0000\u0000\u00c1\u00c2\u0001\u0000\u0000\u0000\u00c2\u00c3\u0001\u0000"+
		"\u0000\u0000\u00c3\u00c4\u0006\u0011\u0003\u0000\u00c4&\u0001\u0000\u0000"+
		"\u0000\u0016\u0000\u0001\u0002`ejpu|\u0082\u0085\u0088\u008d\u0090\u0095"+
		"\u0098\u009b\u00a1\u00ad\u00b3\u00b7\u00c1\u0004\u0005\u0001\u0000\u0005"+
		"\u0002\u0000\u0006\u0000\u0000\u0004\u0000\u0000";
	public static final ATN _ATN =
		new ATNDeserializer().deserialize(_serializedATN.toCharArray());
	static {
		_decisionToDFA = new DFA[_ATN.getNumberOfDecisions()];
		for (int i = 0; i < _ATN.getNumberOfDecisions(); i++) {
			_decisionToDFA[i] = new DFA(_ATN.getDecisionState(i), i);
		}
	}
}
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

// Generated from NamesLexer.g4 by ANTLR 4.13.2
package uk.co.jackoftradesltd.backend.parser.grammars.names;

import org.antlr.v4.runtime.*;
import org.antlr.v4.runtime.atn.ATN;
import org.antlr.v4.runtime.atn.ATNDeserializer;
import org.antlr.v4.runtime.atn.LexerATNSimulator;
import org.antlr.v4.runtime.atn.PredictionContextCache;
import org.antlr.v4.runtime.dfa.DFA;

@SuppressWarnings({"all", "warnings", "unchecked", "unused", "cast", "CheckReturnValue", "this-escape"})
public class NamesLexer extends Lexer {
	static { RuntimeMetaData.checkVersion("4.13.2", RuntimeMetaData.VERSION); }

	protected static final DFA[] _decisionToDFA;
	protected static final PredictionContextCache _sharedContextCache =
		new PredictionContextCache();
	public static final int
		SECTION=1, WORD=2, INTEGER=3, COMMENT=4, INDENT=5, EOL=6, STRING=7;
	public static final int
		STRING_MODE=1;
	public static String[] channelNames = {
		"DEFAULT_TOKEN_CHANNEL", "HIDDEN"
	};

	public static String[] modeNames = {
		"DEFAULT_MODE", "STRING_MODE"
	};

	private static String[] makeRuleNames() {
		return new String[] {
			"SECTION", "WORD", "INTEGER", "COMMENT", "NL", "NEWLINE", "INDENT", "EOL", 
			"STRING"
		};
	}
	public static final String[] ruleNames = makeRuleNames();

	private static String[] makeLiteralNames() {
		return new String[] {
			null, "'section:'", "'word:'"
		};
	}
	private static final String[] _LITERAL_NAMES = makeLiteralNames();
	private static String[] makeSymbolicNames() {
		return new String[] {
			null, "SECTION", "WORD", "INTEGER", "COMMENT", "INDENT", "EOL", "STRING"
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


	public NamesLexer(CharStream input) {
		super(input);
		_interp = new LexerATNSimulator(this,_ATN,_decisionToDFA,_sharedContextCache);
	}

	@Override
	public String getGrammarFileName() { return "NamesLexer.g4"; }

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
		case 6:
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
		"\u0004\u0000\u0007q\u0006\uffff\uffff\u0006\uffff\uffff\u0002\u0000\u0007"+
		"\u0000\u0002\u0001\u0007\u0001\u0002\u0002\u0007\u0002\u0002\u0003\u0007"+
		"\u0003\u0002\u0004\u0007\u0004\u0002\u0005\u0007\u0005\u0002\u0006\u0007"+
		"\u0006\u0002\u0007\u0007\u0007\u0002\b\u0007\b\u0001\u0000\u0001\u0000"+
		"\u0001\u0000\u0001\u0000\u0001\u0000\u0001\u0000\u0001\u0000\u0001\u0000"+
		"\u0001\u0000\u0001\u0001\u0001\u0001\u0001\u0001\u0001\u0001\u0001\u0001"+
		"\u0001\u0001\u0001\u0001\u0001\u0001\u0001\u0002\u0003\u0002\'\b\u0002"+
		"\u0001\u0002\u0004\u0002*\b\u0002\u000b\u0002\f\u0002+\u0001\u0003\u0001"+
		"\u0003\u0005\u00030\b\u0003\n\u0003\f\u00033\t\u0003\u0001\u0003\u0001"+
		"\u0003\u0003\u00037\b\u0003\u0001\u0003\u0001\u0003\u0001\u0004\u0005"+
		"\u0004<\b\u0004\n\u0004\f\u0004?\t\u0004\u0001\u0004\u0004\u0004B\b\u0004"+
		"\u000b\u0004\f\u0004C\u0001\u0004\u0003\u0004G\b\u0004\u0001\u0004\u0003"+
		"\u0004J\b\u0004\u0001\u0004\u0004\u0004M\b\u0004\u000b\u0004\f\u0004N"+
		"\u0001\u0004\u0003\u0004R\b\u0004\u0001\u0005\u0004\u0005U\b\u0005\u000b"+
		"\u0005\f\u0005V\u0001\u0005\u0003\u0005Z\b\u0005\u0001\u0005\u0003\u0005"+
		"]\b\u0005\u0001\u0006\u0001\u0006\u0004\u0006a\b\u0006\u000b\u0006\f\u0006"+
		"b\u0001\u0006\u0001\u0006\u0001\u0007\u0001\u0007\u0001\u0007\u0001\u0007"+
		"\u0001\b\u0004\bl\b\b\u000b\b\f\bm\u0001\b\u0001\b\u0000\u0000\t\u0002"+
		"\u0001\u0004\u0002\u0006\u0003\b\u0004\n\u0000\f\u0000\u000e\u0005\u0010"+
		"\u0006\u0012\u0007\u0002\u0000\u0001\u0002\u0002\u0000\n\n\r\r\u0002\u0000"+
		"\t\t  |\u0000\u0002\u0001\u0000\u0000\u0000\u0000\u0004\u0001\u0000\u0000"+
		"\u0000\u0000\u0006\u0001\u0000\u0000\u0000\u0000\b\u0001\u0000\u0000\u0000"+
		"\u0000\u000e\u0001\u0000\u0000\u0000\u0000\u0010\u0001\u0000\u0000\u0000"+
		"\u0001\u0012\u0001\u0000\u0000\u0000\u0002\u0014\u0001\u0000\u0000\u0000"+
		"\u0004\u001d\u0001\u0000\u0000\u0000\u0006&\u0001\u0000\u0000\u0000\b"+
		"-\u0001\u0000\u0000\u0000\nQ\u0001\u0000\u0000\u0000\f\\\u0001\u0000\u0000"+
		"\u0000\u000e^\u0001\u0000\u0000\u0000\u0010f\u0001\u0000\u0000\u0000\u0012"+
		"k\u0001\u0000\u0000\u0000\u0014\u0015\u0005s\u0000\u0000\u0015\u0016\u0005"+
		"e\u0000\u0000\u0016\u0017\u0005c\u0000\u0000\u0017\u0018\u0005t\u0000"+
		"\u0000\u0018\u0019\u0005i\u0000\u0000\u0019\u001a\u0005o\u0000\u0000\u001a"+
		"\u001b\u0005n\u0000\u0000\u001b\u001c\u0005:\u0000\u0000\u001c\u0003\u0001"+
		"\u0000\u0000\u0000\u001d\u001e\u0005w\u0000\u0000\u001e\u001f\u0005o\u0000"+
		"\u0000\u001f \u0005r\u0000\u0000 !\u0005d\u0000\u0000!\"\u0005:\u0000"+
		"\u0000\"#\u0001\u0000\u0000\u0000#$\u0006\u0001\u0000\u0000$\u0005\u0001"+
		"\u0000\u0000\u0000%\'\u0005-\u0000\u0000&%\u0001\u0000\u0000\u0000&\'"+
		"\u0001\u0000\u0000\u0000\')\u0001\u0000\u0000\u0000(*\u000209\u0000)("+
		"\u0001\u0000\u0000\u0000*+\u0001\u0000\u0000\u0000+)\u0001\u0000\u0000"+
		"\u0000+,\u0001\u0000\u0000\u0000,\u0007\u0001\u0000\u0000\u0000-1\u0005"+
		"#\u0000\u0000.0\b\u0000\u0000\u0000/.\u0001\u0000\u0000\u000003\u0001"+
		"\u0000\u0000\u00001/\u0001\u0000\u0000\u000012\u0001\u0000\u0000\u0000"+
		"26\u0001\u0000\u0000\u000031\u0001\u0000\u0000\u000047\u0003\n\u0004\u0000"+
		"57\u0005\u0000\u0000\u000164\u0001\u0000\u0000\u000065\u0001\u0000\u0000"+
		"\u000078\u0001\u0000\u0000\u000089\u0006\u0003\u0001\u00009\t\u0001\u0000"+
		"\u0000\u0000:<\u0007\u0001\u0000\u0000;:\u0001\u0000\u0000\u0000<?\u0001"+
		"\u0000\u0000\u0000=;\u0001\u0000\u0000\u0000=>\u0001\u0000\u0000\u0000"+
		">I\u0001\u0000\u0000\u0000?=\u0001\u0000\u0000\u0000@B\u0005\r\u0000\u0000"+
		"A@\u0001\u0000\u0000\u0000BC\u0001\u0000\u0000\u0000CA\u0001\u0000\u0000"+
		"\u0000CD\u0001\u0000\u0000\u0000DF\u0001\u0000\u0000\u0000EG\u0005\n\u0000"+
		"\u0000FE\u0001\u0000\u0000\u0000FG\u0001\u0000\u0000\u0000GJ\u0001\u0000"+
		"\u0000\u0000HJ\u0005\n\u0000\u0000IA\u0001\u0000\u0000\u0000IH\u0001\u0000"+
		"\u0000\u0000JR\u0001\u0000\u0000\u0000KM\u0007\u0001\u0000\u0000LK\u0001"+
		"\u0000\u0000\u0000MN\u0001\u0000\u0000\u0000NL\u0001\u0000\u0000\u0000"+
		"NO\u0001\u0000\u0000\u0000OP\u0001\u0000\u0000\u0000PR\u0005\u0000\u0000"+
		"\u0001Q=\u0001\u0000\u0000\u0000QL\u0001\u0000\u0000\u0000R\u000b\u0001"+
		"\u0000\u0000\u0000SU\u0005\r\u0000\u0000TS\u0001\u0000\u0000\u0000UV\u0001"+
		"\u0000\u0000\u0000VT\u0001\u0000\u0000\u0000VW\u0001\u0000\u0000\u0000"+
		"WY\u0001\u0000\u0000\u0000XZ\u0005\n\u0000\u0000YX\u0001\u0000\u0000\u0000"+
		"YZ\u0001\u0000\u0000\u0000Z]\u0001\u0000\u0000\u0000[]\u0005\n\u0000\u0000"+
		"\\T\u0001\u0000\u0000\u0000\\[\u0001\u0000\u0000\u0000]\r\u0001\u0000"+
		"\u0000\u0000^`\u0004\u0006\u0000\u0000_a\u0007\u0001\u0000\u0000`_\u0001"+
		"\u0000\u0000\u0000ab\u0001\u0000\u0000\u0000b`\u0001\u0000\u0000\u0000"+
		"bc\u0001\u0000\u0000\u0000cd\u0001\u0000\u0000\u0000de\u0006\u0006\u0001"+
		"\u0000e\u000f\u0001\u0000\u0000\u0000fg\u0003\n\u0004\u0000gh\u0001\u0000"+
		"\u0000\u0000hi\u0006\u0007\u0001\u0000i\u0011\u0001\u0000\u0000\u0000"+
		"jl\b\u0000\u0000\u0000kj\u0001\u0000\u0000\u0000lm\u0001\u0000\u0000\u0000"+
		"mk\u0001\u0000\u0000\u0000mn\u0001\u0000\u0000\u0000no\u0001\u0000\u0000"+
		"\u0000op\u0006\b\u0002\u0000p\u0013\u0001\u0000\u0000\u0000\u0011\u0000"+
		"\u0001&+16=CFINQVY\\bm\u0003\u0005\u0001\u0000\u0006\u0000\u0000\u0004"+
		"\u0000\u0000";
	public static final ATN _ATN =
		new ATNDeserializer().deserialize(_serializedATN.toCharArray());
	static {
		_decisionToDFA = new DFA[_ATN.getNumberOfDecisions()];
		for (int i = 0; i < _ATN.getNumberOfDecisions(); i++) {
			_decisionToDFA[i] = new DFA(_ATN.getDecisionState(i), i);
		}
	}
}
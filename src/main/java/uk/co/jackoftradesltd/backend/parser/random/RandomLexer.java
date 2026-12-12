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

// Generated from Random.g4 by ANTLR 4.13.2
package uk.co.jackoftradesltd.backend.parser.random;

import org.antlr.v4.runtime.*;
import org.antlr.v4.runtime.atn.ATN;
import org.antlr.v4.runtime.atn.ATNDeserializer;
import org.antlr.v4.runtime.atn.LexerATNSimulator;
import org.antlr.v4.runtime.atn.PredictionContextCache;
import org.antlr.v4.runtime.dfa.DFA;

@SuppressWarnings({"all", "warnings", "unchecked", "unused", "cast", "CheckReturnValue", "this-escape"})
public class RandomLexer extends Lexer {
	static { RuntimeMetaData.checkVersion("4.13.2", RuntimeMetaData.VERSION); }

	protected static final DFA[] _decisionToDFA;
	protected static final PredictionContextCache _sharedContextCache =
		new PredictionContextCache();
	public static final int
		SPACE=1, D=2, M=3, PLUS=4, MINUS=5, DOLLAR_LETTER=6, SPACE_NUMBER=7, NUMBER=8;
	public static String[] channelNames = {
		"DEFAULT_TOKEN_CHANNEL", "HIDDEN"
	};

	public static String[] modeNames = {
		"DEFAULT_MODE"
	};

	private static String[] makeRuleNames() {
		return new String[] {
			"SPACE", "D", "M", "PLUS", "MINUS", "DOLLAR_LETTER", "SPACE_NUMBER", 
			"NUMBER", "SPACE_CHAR"
		};
	}
	public static final String[] ruleNames = makeRuleNames();

	private static String[] makeLiteralNames() {
		return new String[] {
			null, null, "'d'", null, "'+'", "'-'"
		};
	}
	private static final String[] _LITERAL_NAMES = makeLiteralNames();
	private static String[] makeSymbolicNames() {
		return new String[] {
			null, "SPACE", "D", "M", "PLUS", "MINUS", "DOLLAR_LETTER", "SPACE_NUMBER", 
			"NUMBER"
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


	public RandomLexer(CharStream input) {
		super(input);
		_interp = new LexerATNSimulator(this,_ATN,_decisionToDFA,_sharedContextCache);
	}

	@Override
	public String getGrammarFileName() { return "Random.g4"; }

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
			return SPACE_NUMBER_sempred((RuleContext)_localctx, predIndex);
		}
		return true;
	}
	private boolean SPACE_NUMBER_sempred(RuleContext _localctx, int predIndex) {
		switch (predIndex) {
		case 0:
			return !Character.isDigit(_input.LA(1));
		case 1:
			return _tokenStartCharIndex > 0;
		case 2:
			return !Character.isDigit(_input.LA(1));
		}
		return true;
	}

	public static final String _serializedATN =
		"\u0004\u0000\bW\u0006\uffff\uffff\u0002\u0000\u0007\u0000\u0002\u0001"+
		"\u0007\u0001\u0002\u0002\u0007\u0002\u0002\u0003\u0007\u0003\u0002\u0004"+
		"\u0007\u0004\u0002\u0005\u0007\u0005\u0002\u0006\u0007\u0006\u0002\u0007"+
		"\u0007\u0007\u0002\b\u0007\b\u0001\u0000\u0004\u0000\u0015\b\u0000\u000b"+
		"\u0000\f\u0000\u0016\u0001\u0001\u0001\u0001\u0001\u0002\u0001\u0002\u0001"+
		"\u0003\u0001\u0003\u0001\u0004\u0001\u0004\u0001\u0005\u0001\u0005\u0001"+
		"\u0005\u0001\u0006\u0004\u0006%\b\u0006\u000b\u0006\f\u0006&\u0001\u0006"+
		"\u0001\u0006\u0004\u0006+\b\u0006\u000b\u0006\f\u0006,\u0001\u0006\u0001"+
		"\u0006\u0001\u0006\u0001\u0006\u0001\u0006\u0004\u00064\b\u0006\u000b"+
		"\u0006\f\u00065\u0001\u0006\u0001\u0006\u0005\u0006:\b\u0006\n\u0006\f"+
		"\u0006=\t\u0006\u0001\u0006\u0004\u0006@\b\u0006\u000b\u0006\f\u0006A"+
		"\u0001\u0006\u0004\u0006E\b\u0006\u000b\u0006\f\u0006F\u0001\u0006\u0001"+
		"\u0006\u0004\u0006K\b\u0006\u000b\u0006\f\u0006L\u0003\u0006O\b\u0006"+
		"\u0001\u0007\u0004\u0007R\b\u0007\u000b\u0007\f\u0007S\u0001\b\u0001\b"+
		"\u0000\u0000\t\u0001\u0001\u0003\u0002\u0005\u0003\u0007\u0004\t\u0005"+
		"\u000b\u0006\r\u0007\u000f\b\u0011\u0000\u0001\u0000\u0003\u0002\u0000"+
		"\t\t  \u0002\u0000MMmm\u0002\u0000\t\r  a\u0000\u0001\u0001\u0000\u0000"+
		"\u0000\u0000\u0003\u0001\u0000\u0000\u0000\u0000\u0005\u0001\u0000\u0000"+
		"\u0000\u0000\u0007\u0001\u0000\u0000\u0000\u0000\t\u0001\u0000\u0000\u0000"+
		"\u0000\u000b\u0001\u0000\u0000\u0000\u0000\r\u0001\u0000\u0000\u0000\u0000"+
		"\u000f\u0001\u0000\u0000\u0000\u0001\u0014\u0001\u0000\u0000\u0000\u0003"+
		"\u0018\u0001\u0000\u0000\u0000\u0005\u001a\u0001\u0000\u0000\u0000\u0007"+
		"\u001c\u0001\u0000\u0000\u0000\t\u001e\u0001\u0000\u0000\u0000\u000b "+
		"\u0001\u0000\u0000\u0000\rN\u0001\u0000\u0000\u0000\u000fQ\u0001\u0000"+
		"\u0000\u0000\u0011U\u0001\u0000\u0000\u0000\u0013\u0015\u0007\u0000\u0000"+
		"\u0000\u0014\u0013\u0001\u0000\u0000\u0000\u0015\u0016\u0001\u0000\u0000"+
		"\u0000\u0016\u0014\u0001\u0000\u0000\u0000\u0016\u0017\u0001\u0000\u0000"+
		"\u0000\u0017\u0002\u0001\u0000\u0000\u0000\u0018\u0019\u0005d\u0000\u0000"+
		"\u0019\u0004\u0001\u0000\u0000\u0000\u001a\u001b\u0007\u0001\u0000\u0000"+
		"\u001b\u0006\u0001\u0000\u0000\u0000\u001c\u001d\u0005+\u0000\u0000\u001d"+
		"\b\u0001\u0000\u0000\u0000\u001e\u001f\u0005-\u0000\u0000\u001f\n\u0001"+
		"\u0000\u0000\u0000 !\u0005$\u0000\u0000!\"\u0002AZ\u0000\"\f\u0001\u0000"+
		"\u0000\u0000#%\u0003\u0011\b\u0000$#\u0001\u0000\u0000\u0000%&\u0001\u0000"+
		"\u0000\u0000&$\u0001\u0000\u0000\u0000&\'\u0001\u0000\u0000\u0000\'(\u0001"+
		"\u0000\u0000\u0000(*\u0005-\u0000\u0000)+\u00050\u0000\u0000*)\u0001\u0000"+
		"\u0000\u0000+,\u0001\u0000\u0000\u0000,*\u0001\u0000\u0000\u0000,-\u0001"+
		"\u0000\u0000\u0000-.\u0001\u0000\u0000\u0000./\u0004\u0006\u0000\u0000"+
		"/O\u0001\u0000\u0000\u000001\u0004\u0006\u0001\u000013\u0005-\u0000\u0000"+
		"24\u00050\u0000\u000032\u0001\u0000\u0000\u000045\u0001\u0000\u0000\u0000"+
		"53\u0001\u0000\u0000\u000056\u0001\u0000\u0000\u000067\u0001\u0000\u0000"+
		"\u00007O\u0004\u0006\u0002\u00008:\u0003\u0011\b\u000098\u0001\u0000\u0000"+
		"\u0000:=\u0001\u0000\u0000\u0000;9\u0001\u0000\u0000\u0000;<\u0001\u0000"+
		"\u0000\u0000<?\u0001\u0000\u0000\u0000=;\u0001\u0000\u0000\u0000>@\u0002"+
		"09\u0000?>\u0001\u0000\u0000\u0000@A\u0001\u0000\u0000\u0000A?\u0001\u0000"+
		"\u0000\u0000AB\u0001\u0000\u0000\u0000BO\u0001\u0000\u0000\u0000CE\u0003"+
		"\u0011\b\u0000DC\u0001\u0000\u0000\u0000EF\u0001\u0000\u0000\u0000FD\u0001"+
		"\u0000\u0000\u0000FG\u0001\u0000\u0000\u0000GH\u0001\u0000\u0000\u0000"+
		"HJ\u0003\u0007\u0003\u0000IK\u000209\u0000JI\u0001\u0000\u0000\u0000K"+
		"L\u0001\u0000\u0000\u0000LJ\u0001\u0000\u0000\u0000LM\u0001\u0000\u0000"+
		"\u0000MO\u0001\u0000\u0000\u0000N$\u0001\u0000\u0000\u0000N0\u0001\u0000"+
		"\u0000\u0000N;\u0001\u0000\u0000\u0000ND\u0001\u0000\u0000\u0000O\u000e"+
		"\u0001\u0000\u0000\u0000PR\u000209\u0000QP\u0001\u0000\u0000\u0000RS\u0001"+
		"\u0000\u0000\u0000SQ\u0001\u0000\u0000\u0000ST\u0001\u0000\u0000\u0000"+
		"T\u0010\u0001\u0000\u0000\u0000UV\u0007\u0002\u0000\u0000V\u0012\u0001"+
		"\u0000\u0000\u0000\u000b\u0000\u0016&,5;AFLNS\u0000";
	public static final ATN _ATN =
		new ATNDeserializer().deserialize(_serializedATN.toCharArray());
	static {
		_decisionToDFA = new DFA[_ATN.getNumberOfDecisions()];
		for (int i = 0; i < _ATN.getNumberOfDecisions(); i++) {
			_decisionToDFA[i] = new DFA(_ATN.getDecisionState(i), i);
		}
	}
}
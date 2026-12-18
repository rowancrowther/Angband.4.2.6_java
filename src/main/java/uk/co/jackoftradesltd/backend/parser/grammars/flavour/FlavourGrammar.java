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

// Generated from FlavourGrammar.g4 by ANTLR 4.13.2
package uk.co.jackoftradesltd.backend.parser.grammars.flavour;

import org.antlr.v4.runtime.*;
import org.antlr.v4.runtime.atn.ATN;
import org.antlr.v4.runtime.atn.ATNDeserializer;
import org.antlr.v4.runtime.atn.ParserATNSimulator;
import org.antlr.v4.runtime.atn.PredictionContextCache;
import org.antlr.v4.runtime.dfa.DFA;
import org.antlr.v4.runtime.tree.ParseTreeListener;
import org.antlr.v4.runtime.tree.ParseTreeVisitor;
import org.antlr.v4.runtime.tree.TerminalNode;
import uk.co.jackoftradesltd.backend.parser.flavour.FlavourKindParseRecord;
import uk.co.jackoftradesltd.backend.parser.flavour.FlavourParseRecord;

import java.util.ArrayList;
import java.util.List;

@SuppressWarnings({"all", "warnings", "unchecked", "unused", "cast", "CheckReturnValue", "this-escape"})
public class FlavourGrammar extends Parser {
	static { RuntimeMetaData.checkVersion("4.13.2", RuntimeMetaData.VERSION); }

	protected static final DFA[] _decisionToDFA;
	protected static final PredictionContextCache _sharedContextCache =
		new PredictionContextCache();
	public static final int
		KIND=1, FIXED=2, FLAVOUR=3, INTEGER=4, COMMENT=5, INDENT=6, EOL=7, TVALUE=8, 
		KIND_COLON=9, GLYPH=10, KIND_GLYPH_EOL=11, FL_STRING=12, FL_EOL=13, FT_STRING=14, 
		FT_COLON=15, FT_EOL=16, FS_STRING=17, FS_COLON=18, FF_STRING=19, FF_COLON=20, 
		FIRST_STRING=21, FIRST_COLON=22, FIRST_DELIM_EOL=23, SECOND_COLON=24, 
		SECOND_STRING=25, SECOND_DELIM_EOL=26, THIRD_STRING=27, THIRD_DELIM_EOL=28;
	public static final int
		RULE_kind = 0, RULE_fixed = 1, RULE_flavour = 2, RULE_fixedOrFlavourBlock = 3, 
		RULE_section = 4, RULE_file = 5;
	private static String[] makeRuleNames() {
		return new String[] {
			"kind", "fixed", "flavour", "fixedOrFlavourBlock", "section", "file"
		};
	}
	public static final String[] ruleNames = makeRuleNames();

	private static String[] makeLiteralNames() {
		return new String[] {
			null, "'kind:'", "'fixed:'", "'flavor:'"
		};
	}
	private static final String[] _LITERAL_NAMES = makeLiteralNames();
	private static String[] makeSymbolicNames() {
		return new String[] {
			null, "KIND", "FIXED", "FLAVOUR", "INTEGER", "COMMENT", "INDENT", "EOL", 
			"TVALUE", "KIND_COLON", "GLYPH", "KIND_GLYPH_EOL", "FL_STRING", "FL_EOL", 
			"FT_STRING", "FT_COLON", "FT_EOL", "FS_STRING", "FS_COLON", "FF_STRING", 
			"FF_COLON", "FIRST_STRING", "FIRST_COLON", "FIRST_DELIM_EOL", "SECOND_COLON", 
			"SECOND_STRING", "SECOND_DELIM_EOL", "THIRD_STRING", "THIRD_DELIM_EOL"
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

	@Override
	public String getGrammarFileName() { return "FlavourGrammar.g4"; }

	@Override
	public String[] getRuleNames() { return ruleNames; }

	@Override
	public String getSerializedATN() { return _serializedATN; }

	@Override
	public ATN getATN() { return _ATN; }

	public FlavourGrammar(TokenStream input) {
		super(input);
		_interp = new ParserATNSimulator(this,_ATN,_decisionToDFA,_sharedContextCache);
	}

	@SuppressWarnings("CheckReturnValue")
	public static class KindContext extends ParserRuleContext {
		public String tVal;
		public String glyph;
		public Token t;
		public Token g;
		public TerminalNode KIND() { return getToken(FlavourGrammar.KIND, 0); }
		public TerminalNode KIND_COLON() { return getToken(FlavourGrammar.KIND_COLON, 0); }
		public TerminalNode TVALUE() { return getToken(FlavourGrammar.TVALUE, 0); }
		public TerminalNode GLYPH() { return getToken(FlavourGrammar.GLYPH, 0); }
		public KindContext(ParserRuleContext parent, int invokingState) {
			super(parent, invokingState);
		}
		@Override public int getRuleIndex() { return RULE_kind; }
		@Override
		public void enterRule(ParseTreeListener listener) {
			if ( listener instanceof FlavourGrammarListener ) ((FlavourGrammarListener)listener).enterKind(this);
		}
		@Override
		public void exitRule(ParseTreeListener listener) {
			if ( listener instanceof FlavourGrammarListener ) ((FlavourGrammarListener)listener).exitKind(this);
		}
		@Override
		public <T> T accept(ParseTreeVisitor<? extends T> visitor) {
			if ( visitor instanceof FlavourGrammarVisitor ) return ((FlavourGrammarVisitor<? extends T>)visitor).visitKind(this);
			else return visitor.visitChildren(this);
		}
	}

	public final KindContext kind() throws RecognitionException {
		KindContext _localctx = new KindContext(_ctx, getState());
		enterRule(_localctx, 0, RULE_kind);
		try {
			enterOuterAlt(_localctx, 1);
			{
			setState(12);
			match(KIND);
			setState(13);
			((KindContext)_localctx).t = match(TVALUE);
			setState(14);
			match(KIND_COLON);
			setState(15);
			((KindContext)_localctx).g = match(GLYPH);
			 ((KindContext)_localctx).tVal =  ((KindContext)_localctx).t.getText(); ((KindContext)_localctx).glyph =  ((KindContext)_localctx).g.getText(); 
			}
		}
		catch (RecognitionException re) {
			_localctx.exception = re;
			_errHandler.reportError(this, re);
			_errHandler.recover(this, re);
		}
		finally {
			exitRule();
		}
		return _localctx;
	}

	@SuppressWarnings("CheckReturnValue")
	public static class FixedContext extends ParserRuleContext {
		public String index;
		public String sval;
		public String colour;
		public String text;
		public Token i;
		public Token s;
		public Token c;
		public Token t;
		public TerminalNode FIXED() { return getToken(FlavourGrammar.FIXED, 0); }
		public TerminalNode FF_COLON() { return getToken(FlavourGrammar.FF_COLON, 0); }
		public TerminalNode FS_COLON() { return getToken(FlavourGrammar.FS_COLON, 0); }
		public TerminalNode FF_STRING() { return getToken(FlavourGrammar.FF_STRING, 0); }
		public TerminalNode FS_STRING() { return getToken(FlavourGrammar.FS_STRING, 0); }
		public TerminalNode FT_STRING() { return getToken(FlavourGrammar.FT_STRING, 0); }
		public TerminalNode FT_COLON() { return getToken(FlavourGrammar.FT_COLON, 0); }
		public TerminalNode FL_STRING() { return getToken(FlavourGrammar.FL_STRING, 0); }
		public FixedContext(ParserRuleContext parent, int invokingState) {
			super(parent, invokingState);
		}
		@Override public int getRuleIndex() { return RULE_fixed; }
		@Override
		public void enterRule(ParseTreeListener listener) {
			if ( listener instanceof FlavourGrammarListener ) ((FlavourGrammarListener)listener).enterFixed(this);
		}
		@Override
		public void exitRule(ParseTreeListener listener) {
			if ( listener instanceof FlavourGrammarListener ) ((FlavourGrammarListener)listener).exitFixed(this);
		}
		@Override
		public <T> T accept(ParseTreeVisitor<? extends T> visitor) {
			if ( visitor instanceof FlavourGrammarVisitor ) return ((FlavourGrammarVisitor<? extends T>)visitor).visitFixed(this);
			else return visitor.visitChildren(this);
		}
	}

	public final FixedContext fixed() throws RecognitionException {
		FixedContext _localctx = new FixedContext(_ctx, getState());
		enterRule(_localctx, 2, RULE_fixed);
		 ((FixedContext)_localctx).text =  null; 
		int _la;
		try {
			enterOuterAlt(_localctx, 1);
			{
			setState(18);
			match(FIXED);
			setState(19);
			((FixedContext)_localctx).i = match(FF_STRING);
			setState(20);
			match(FF_COLON);
			setState(21);
			((FixedContext)_localctx).s = match(FS_STRING);
			setState(22);
			match(FS_COLON);
			setState(23);
			((FixedContext)_localctx).c = match(FT_STRING);
			setState(29);
			_errHandler.sync(this);
			_la = _input.LA(1);
			if (_la==FT_COLON) {
				{
				setState(24);
				match(FT_COLON);
				setState(27);
				_errHandler.sync(this);
				_la = _input.LA(1);
				if (_la==FL_STRING) {
					{
					setState(25);
					((FixedContext)_localctx).t = match(FL_STRING);
					 ((FixedContext)_localctx).text =  ((FixedContext)_localctx).t.getText(); 
					}
				}

				}
			}

			 ((FixedContext)_localctx).index =  ((FixedContext)_localctx).i.getText(); ((FixedContext)_localctx).sval =  ((FixedContext)_localctx).s.getText();
			              ((FixedContext)_localctx).colour =  ((FixedContext)_localctx).c.getText(); 
			}
		}
		catch (RecognitionException re) {
			_localctx.exception = re;
			_errHandler.reportError(this, re);
			_errHandler.recover(this, re);
		}
		finally {
			exitRule();
		}
		return _localctx;
	}

	@SuppressWarnings("CheckReturnValue")
	public static class FlavourContext extends ParserRuleContext {
		public String index;
		public String colour;
		public String text;
		public Token i;
		public Token c;
		public Token t;
		public TerminalNode FLAVOUR() { return getToken(FlavourGrammar.FLAVOUR, 0); }
		public TerminalNode FIRST_COLON() { return getToken(FlavourGrammar.FIRST_COLON, 0); }
		public TerminalNode FIRST_STRING() { return getToken(FlavourGrammar.FIRST_STRING, 0); }
		public TerminalNode SECOND_STRING() { return getToken(FlavourGrammar.SECOND_STRING, 0); }
		public TerminalNode SECOND_COLON() { return getToken(FlavourGrammar.SECOND_COLON, 0); }
		public TerminalNode THIRD_STRING() { return getToken(FlavourGrammar.THIRD_STRING, 0); }
		public FlavourContext(ParserRuleContext parent, int invokingState) {
			super(parent, invokingState);
		}
		@Override public int getRuleIndex() { return RULE_flavour; }
		@Override
		public void enterRule(ParseTreeListener listener) {
			if ( listener instanceof FlavourGrammarListener ) ((FlavourGrammarListener)listener).enterFlavour(this);
		}
		@Override
		public void exitRule(ParseTreeListener listener) {
			if ( listener instanceof FlavourGrammarListener ) ((FlavourGrammarListener)listener).exitFlavour(this);
		}
		@Override
		public <T> T accept(ParseTreeVisitor<? extends T> visitor) {
			if ( visitor instanceof FlavourGrammarVisitor ) return ((FlavourGrammarVisitor<? extends T>)visitor).visitFlavour(this);
			else return visitor.visitChildren(this);
		}
	}

	public final FlavourContext flavour() throws RecognitionException {
		FlavourContext _localctx = new FlavourContext(_ctx, getState());
		enterRule(_localctx, 4, RULE_flavour);
		 ((FlavourContext)_localctx).text =  null; 
		int _la;
		try {
			enterOuterAlt(_localctx, 1);
			{
			setState(33);
			match(FLAVOUR);
			setState(34);
			((FlavourContext)_localctx).i = match(FIRST_STRING);
			setState(35);
			match(FIRST_COLON);
			setState(36);
			((FlavourContext)_localctx).c = match(SECOND_STRING);
			 ((FlavourContext)_localctx).index =  ((FlavourContext)_localctx).i.getText();
			                       ((FlavourContext)_localctx).colour =  ((FlavourContext)_localctx).c.getText(); 
			setState(43);
			_errHandler.sync(this);
			_la = _input.LA(1);
			if (_la==SECOND_COLON) {
				{
				setState(38);
				match(SECOND_COLON);
				setState(41);
				_errHandler.sync(this);
				_la = _input.LA(1);
				if (_la==THIRD_STRING) {
					{
					setState(39);
					((FlavourContext)_localctx).t = match(THIRD_STRING);
					 ((FlavourContext)_localctx).text =  ((FlavourContext)_localctx).t.getText(); 
					}
				}

				}
			}

			}
		}
		catch (RecognitionException re) {
			_localctx.exception = re;
			_errHandler.reportError(this, re);
			_errHandler.recover(this, re);
		}
		finally {
			exitRule();
		}
		return _localctx;
	}

	@SuppressWarnings("CheckReturnValue")
	public static class FixedOrFlavourBlockContext extends ParserRuleContext {
		public List<FlavourParseRecord> flavours;
		public FixedContext fixed;
		public FlavourContext flavour;
		public List<FixedContext> fixed() {
			return getRuleContexts(FixedContext.class);
		}
		public FixedContext fixed(int i) {
			return getRuleContext(FixedContext.class,i);
		}
		public List<FlavourContext> flavour() {
			return getRuleContexts(FlavourContext.class);
		}
		public FlavourContext flavour(int i) {
			return getRuleContext(FlavourContext.class,i);
		}
		public FixedOrFlavourBlockContext(ParserRuleContext parent, int invokingState) {
			super(parent, invokingState);
		}
		@Override public int getRuleIndex() { return RULE_fixedOrFlavourBlock; }
		@Override
		public void enterRule(ParseTreeListener listener) {
			if ( listener instanceof FlavourGrammarListener ) ((FlavourGrammarListener)listener).enterFixedOrFlavourBlock(this);
		}
		@Override
		public void exitRule(ParseTreeListener listener) {
			if ( listener instanceof FlavourGrammarListener ) ((FlavourGrammarListener)listener).exitFixedOrFlavourBlock(this);
		}
		@Override
		public <T> T accept(ParseTreeVisitor<? extends T> visitor) {
			if ( visitor instanceof FlavourGrammarVisitor ) return ((FlavourGrammarVisitor<? extends T>)visitor).visitFixedOrFlavourBlock(this);
			else return visitor.visitChildren(this);
		}
	}

	public final FixedOrFlavourBlockContext fixedOrFlavourBlock() throws RecognitionException {
		FixedOrFlavourBlockContext _localctx = new FixedOrFlavourBlockContext(_ctx, getState());
		enterRule(_localctx, 6, RULE_fixedOrFlavourBlock);
		 ((FixedOrFlavourBlockContext)_localctx).flavours =  new ArrayList<>(); 
		try {
			int _alt;
			enterOuterAlt(_localctx, 1);
			{
			setState(51); 
			_errHandler.sync(this);
			_alt = 1;
			do {
				switch (_alt) {
				case 1:
					{
					setState(51);
					_errHandler.sync(this);
					switch (_input.LA(1)) {
					case FIXED:
						{
						setState(45);
						((FixedOrFlavourBlockContext)_localctx).fixed = fixed();
						 _localctx.flavours.add(new FlavourParseRecord(((FixedOrFlavourBlockContext)_localctx).fixed.index,
						                    ((FixedOrFlavourBlockContext)_localctx).fixed.sval, ((FixedOrFlavourBlockContext)_localctx).fixed.colour, ((FixedOrFlavourBlockContext)_localctx).fixed.text,
						                    (((FixedOrFlavourBlockContext)_localctx).fixed!=null?(((FixedOrFlavourBlockContext)_localctx).fixed.start):null).getLine())); 
						}
						break;
					case FLAVOUR:
						{
						setState(48);
						((FixedOrFlavourBlockContext)_localctx).flavour = flavour();
						 _localctx.flavours.add(new FlavourParseRecord(((FixedOrFlavourBlockContext)_localctx).flavour.index,
						                    null, ((FixedOrFlavourBlockContext)_localctx).flavour.colour, ((FixedOrFlavourBlockContext)_localctx).flavour.text,
						                    (((FixedOrFlavourBlockContext)_localctx).flavour!=null?(((FixedOrFlavourBlockContext)_localctx).flavour.start):null).getLine())); 
						}
						break;
					default:
						throw new NoViableAltException(this);
					}
					}
					break;
				default:
					throw new NoViableAltException(this);
				}
				setState(53); 
				_errHandler.sync(this);
				_alt = getInterpreter().adaptivePredict(_input,5,_ctx);
			} while ( _alt!=2 && _alt!=org.antlr.v4.runtime.atn.ATN.INVALID_ALT_NUMBER );
			}
		}
		catch (RecognitionException re) {
			_localctx.exception = re;
			_errHandler.reportError(this, re);
			_errHandler.recover(this, re);
		}
		finally {
			exitRule();
		}
		return _localctx;
	}

	@SuppressWarnings("CheckReturnValue")
	public static class SectionContext extends ParserRuleContext {
		public FlavourKindParseRecord kinds;
		public KindContext kind;
		public FixedOrFlavourBlockContext fixedOrFlavourBlock;
		public KindContext kind() {
			return getRuleContext(KindContext.class,0);
		}
		public List<FixedOrFlavourBlockContext> fixedOrFlavourBlock() {
			return getRuleContexts(FixedOrFlavourBlockContext.class);
		}
		public FixedOrFlavourBlockContext fixedOrFlavourBlock(int i) {
			return getRuleContext(FixedOrFlavourBlockContext.class,i);
		}
		public SectionContext(ParserRuleContext parent, int invokingState) {
			super(parent, invokingState);
		}
		@Override public int getRuleIndex() { return RULE_section; }
		@Override
		public void enterRule(ParseTreeListener listener) {
			if ( listener instanceof FlavourGrammarListener ) ((FlavourGrammarListener)listener).enterSection(this);
		}
		@Override
		public void exitRule(ParseTreeListener listener) {
			if ( listener instanceof FlavourGrammarListener ) ((FlavourGrammarListener)listener).exitSection(this);
		}
		@Override
		public <T> T accept(ParseTreeVisitor<? extends T> visitor) {
			if ( visitor instanceof FlavourGrammarVisitor ) return ((FlavourGrammarVisitor<? extends T>)visitor).visitSection(this);
			else return visitor.visitChildren(this);
		}
	}

	public final SectionContext section() throws RecognitionException {
		SectionContext _localctx = new SectionContext(_ctx, getState());
		enterRule(_localctx, 8, RULE_section);
		int _la;
		try {
			enterOuterAlt(_localctx, 1);
			{
			setState(55);
			((SectionContext)_localctx).kind = kind();
			((SectionContext)_localctx).kinds =  new FlavourKindParseRecord(((SectionContext)_localctx).kind.tVal, ((SectionContext)_localctx).kind.glyph,
			                                                      new ArrayList<>(),
			                                                      (((SectionContext)_localctx).kind!=null?(((SectionContext)_localctx).kind.start):null).getLine());
			setState(62);
			_errHandler.sync(this);
			_la = _input.LA(1);
			while (_la==FIXED || _la==FLAVOUR) {
				{
				{
				setState(57);
				((SectionContext)_localctx).fixedOrFlavourBlock = fixedOrFlavourBlock();

				                ((SectionContext)_localctx).kinds =  _localctx.kinds.appendFlavours(((SectionContext)_localctx).fixedOrFlavourBlock.flavours);
				            
				}
				}
				setState(64);
				_errHandler.sync(this);
				_la = _input.LA(1);
			}
			}
		}
		catch (RecognitionException re) {
			_localctx.exception = re;
			_errHandler.reportError(this, re);
			_errHandler.recover(this, re);
		}
		finally {
			exitRule();
		}
		return _localctx;
	}

	@SuppressWarnings("CheckReturnValue")
	public static class FileContext extends ParserRuleContext {
		public List<FlavourKindParseRecord> sections;
		public SectionContext section;
		public TerminalNode EOF() { return getToken(FlavourGrammar.EOF, 0); }
		public List<SectionContext> section() {
			return getRuleContexts(SectionContext.class);
		}
		public SectionContext section(int i) {
			return getRuleContext(SectionContext.class,i);
		}
		public FileContext(ParserRuleContext parent, int invokingState) {
			super(parent, invokingState);
		}
		@Override public int getRuleIndex() { return RULE_file; }
		@Override
		public void enterRule(ParseTreeListener listener) {
			if ( listener instanceof FlavourGrammarListener ) ((FlavourGrammarListener)listener).enterFile(this);
		}
		@Override
		public void exitRule(ParseTreeListener listener) {
			if ( listener instanceof FlavourGrammarListener ) ((FlavourGrammarListener)listener).exitFile(this);
		}
		@Override
		public <T> T accept(ParseTreeVisitor<? extends T> visitor) {
			if ( visitor instanceof FlavourGrammarVisitor ) return ((FlavourGrammarVisitor<? extends T>)visitor).visitFile(this);
			else return visitor.visitChildren(this);
		}
	}

	public final FileContext file() throws RecognitionException {
		FileContext _localctx = new FileContext(_ctx, getState());
		enterRule(_localctx, 10, RULE_file);
		 ((FileContext)_localctx).sections =  new ArrayList<>(); 
		int _la;
		try {
			enterOuterAlt(_localctx, 1);
			{
			setState(70);
			_errHandler.sync(this);
			_la = _input.LA(1);
			while (_la==KIND) {
				{
				{
				setState(65);
				((FileContext)_localctx).section = section();
				 _localctx.sections.add(((FileContext)_localctx).section.kinds); 
				}
				}
				setState(72);
				_errHandler.sync(this);
				_la = _input.LA(1);
			}
			setState(73);
			match(EOF);
			}
		}
		catch (RecognitionException re) {
			_localctx.exception = re;
			_errHandler.reportError(this, re);
			_errHandler.recover(this, re);
		}
		finally {
			exitRule();
		}
		return _localctx;
	}

	public static final String _serializedATN =
		"\u0004\u0001\u001cL\u0002\u0000\u0007\u0000\u0002\u0001\u0007\u0001\u0002"+
		"\u0002\u0007\u0002\u0002\u0003\u0007\u0003\u0002\u0004\u0007\u0004\u0002"+
		"\u0005\u0007\u0005\u0001\u0000\u0001\u0000\u0001\u0000\u0001\u0000\u0001"+
		"\u0000\u0001\u0000\u0001\u0001\u0001\u0001\u0001\u0001\u0001\u0001\u0001"+
		"\u0001\u0001\u0001\u0001\u0001\u0001\u0001\u0001\u0001\u0003\u0001\u001c"+
		"\b\u0001\u0003\u0001\u001e\b\u0001\u0001\u0001\u0001\u0001\u0001\u0002"+
		"\u0001\u0002\u0001\u0002\u0001\u0002\u0001\u0002\u0001\u0002\u0001\u0002"+
		"\u0001\u0002\u0003\u0002*\b\u0002\u0003\u0002,\b\u0002\u0001\u0003\u0001"+
		"\u0003\u0001\u0003\u0001\u0003\u0001\u0003\u0001\u0003\u0004\u00034\b"+
		"\u0003\u000b\u0003\f\u00035\u0001\u0004\u0001\u0004\u0001\u0004\u0001"+
		"\u0004\u0001\u0004\u0005\u0004=\b\u0004\n\u0004\f\u0004@\t\u0004\u0001"+
		"\u0005\u0001\u0005\u0001\u0005\u0005\u0005E\b\u0005\n\u0005\f\u0005H\t"+
		"\u0005\u0001\u0005\u0001\u0005\u0001\u0005\u0000\u0000\u0006\u0000\u0002"+
		"\u0004\u0006\b\n\u0000\u0000M\u0000\f\u0001\u0000\u0000\u0000\u0002\u0012"+
		"\u0001\u0000\u0000\u0000\u0004!\u0001\u0000\u0000\u0000\u00063\u0001\u0000"+
		"\u0000\u0000\b7\u0001\u0000\u0000\u0000\nF\u0001\u0000\u0000\u0000\f\r"+
		"\u0005\u0001\u0000\u0000\r\u000e\u0005\b\u0000\u0000\u000e\u000f\u0005"+
		"\t\u0000\u0000\u000f\u0010\u0005\n\u0000\u0000\u0010\u0011\u0006\u0000"+
		"\uffff\uffff\u0000\u0011\u0001\u0001\u0000\u0000\u0000\u0012\u0013\u0005"+
		"\u0002\u0000\u0000\u0013\u0014\u0005\u0013\u0000\u0000\u0014\u0015\u0005"+
		"\u0014\u0000\u0000\u0015\u0016\u0005\u0011\u0000\u0000\u0016\u0017\u0005"+
		"\u0012\u0000\u0000\u0017\u001d\u0005\u000e\u0000\u0000\u0018\u001b\u0005"+
		"\u000f\u0000\u0000\u0019\u001a\u0005\f\u0000\u0000\u001a\u001c\u0006\u0001"+
		"\uffff\uffff\u0000\u001b\u0019\u0001\u0000\u0000\u0000\u001b\u001c\u0001"+
		"\u0000\u0000\u0000\u001c\u001e\u0001\u0000\u0000\u0000\u001d\u0018\u0001"+
		"\u0000\u0000\u0000\u001d\u001e\u0001\u0000\u0000\u0000\u001e\u001f\u0001"+
		"\u0000\u0000\u0000\u001f \u0006\u0001\uffff\uffff\u0000 \u0003\u0001\u0000"+
		"\u0000\u0000!\"\u0005\u0003\u0000\u0000\"#\u0005\u0015\u0000\u0000#$\u0005"+
		"\u0016\u0000\u0000$%\u0005\u0019\u0000\u0000%+\u0006\u0002\uffff\uffff"+
		"\u0000&)\u0005\u0018\u0000\u0000\'(\u0005\u001b\u0000\u0000(*\u0006\u0002"+
		"\uffff\uffff\u0000)\'\u0001\u0000\u0000\u0000)*\u0001\u0000\u0000\u0000"+
		"*,\u0001\u0000\u0000\u0000+&\u0001\u0000\u0000\u0000+,\u0001\u0000\u0000"+
		"\u0000,\u0005\u0001\u0000\u0000\u0000-.\u0003\u0002\u0001\u0000./\u0006"+
		"\u0003\uffff\uffff\u0000/4\u0001\u0000\u0000\u000001\u0003\u0004\u0002"+
		"\u000012\u0006\u0003\uffff\uffff\u000024\u0001\u0000\u0000\u00003-\u0001"+
		"\u0000\u0000\u000030\u0001\u0000\u0000\u000045\u0001\u0000\u0000\u0000"+
		"53\u0001\u0000\u0000\u000056\u0001\u0000\u0000\u00006\u0007\u0001\u0000"+
		"\u0000\u000078\u0003\u0000\u0000\u00008>\u0006\u0004\uffff\uffff\u0000"+
		"9:\u0003\u0006\u0003\u0000:;\u0006\u0004\uffff\uffff\u0000;=\u0001\u0000"+
		"\u0000\u0000<9\u0001\u0000\u0000\u0000=@\u0001\u0000\u0000\u0000><\u0001"+
		"\u0000\u0000\u0000>?\u0001\u0000\u0000\u0000?\t\u0001\u0000\u0000\u0000"+
		"@>\u0001\u0000\u0000\u0000AB\u0003\b\u0004\u0000BC\u0006\u0005\uffff\uffff"+
		"\u0000CE\u0001\u0000\u0000\u0000DA\u0001\u0000\u0000\u0000EH\u0001\u0000"+
		"\u0000\u0000FD\u0001\u0000\u0000\u0000FG\u0001\u0000\u0000\u0000GI\u0001"+
		"\u0000\u0000\u0000HF\u0001\u0000\u0000\u0000IJ\u0005\u0000\u0000\u0001"+
		"J\u000b\u0001\u0000\u0000\u0000\b\u001b\u001d)+35>F";
	public static final ATN _ATN =
		new ATNDeserializer().deserialize(_serializedATN.toCharArray());
	static {
		_decisionToDFA = new DFA[_ATN.getNumberOfDecisions()];
		for (int i = 0; i < _ATN.getNumberOfDecisions(); i++) {
			_decisionToDFA[i] = new DFA(_ATN.getDecisionState(i), i);
		}
	}
}
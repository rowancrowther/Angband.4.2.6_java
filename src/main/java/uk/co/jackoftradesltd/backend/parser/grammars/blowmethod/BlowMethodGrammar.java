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

// Generated from BlowMethodGrammar.g4 by ANTLR 4.13.2
package uk.co.jackoftradesltd.backend.parser.grammars.blowmethod;

import org.antlr.v4.runtime.*;
import org.antlr.v4.runtime.atn.ATN;
import org.antlr.v4.runtime.atn.ATNDeserializer;
import org.antlr.v4.runtime.atn.ParserATNSimulator;
import org.antlr.v4.runtime.atn.PredictionContextCache;
import org.antlr.v4.runtime.dfa.DFA;
import org.antlr.v4.runtime.tree.ParseTreeListener;
import org.antlr.v4.runtime.tree.ParseTreeVisitor;
import org.antlr.v4.runtime.tree.TerminalNode;
import uk.co.jackoftradesltd.backend.parser.blowmethod.BlowMethodParseRecord;

import java.util.ArrayList;
import java.util.List;

@SuppressWarnings({"all", "warnings", "unchecked", "unused", "cast", "CheckReturnValue", "this-escape"})
public class BlowMethodGrammar extends Parser {
	static { RuntimeMetaData.checkVersion("4.13.2", RuntimeMetaData.VERSION); }

	protected static final DFA[] _decisionToDFA;
	protected static final PredictionContextCache _sharedContextCache =
		new PredictionContextCache();
	public static final int
		NAME=1, CUT=2, STUN=3, MISS=4, PHYS=5, MSG=6, ACT=7, DESC=8, COMMENT=9, 
		INDENT=10, EOL=11, BOOL_INT=12, BOOL_EOL=13, STRING=14, FREE_TEXT_EOL=15;
	public static final int
		RULE_name = 0, RULE_cut = 1, RULE_stun = 2, RULE_miss = 3, RULE_phys = 4, 
		RULE_msg = 5, RULE_act = 6, RULE_desc = 7, RULE_blow = 8, RULE_file = 9;
	private static String[] makeRuleNames() {
		return new String[] {
			"name", "cut", "stun", "miss", "phys", "msg", "act", "desc", "blow", 
			"file"
		};
	}
	public static final String[] ruleNames = makeRuleNames();

	private static String[] makeLiteralNames() {
		return new String[] {
			null, "'name:'", "'cut:'", "'stun:'", "'miss:'", "'phys:'", "'msg:'", 
			"'act:'", "'desc:'"
		};
	}
	private static final String[] _LITERAL_NAMES = makeLiteralNames();
	private static String[] makeSymbolicNames() {
		return new String[] {
			null, "NAME", "CUT", "STUN", "MISS", "PHYS", "MSG", "ACT", "DESC", "COMMENT", 
			"INDENT", "EOL", "BOOL_INT", "BOOL_EOL", "STRING", "FREE_TEXT_EOL"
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
	public String getGrammarFileName() { return "BlowMethodGrammar.g4"; }

	@Override
	public String[] getRuleNames() { return ruleNames; }

	@Override
	public String getSerializedATN() { return _serializedATN; }

	@Override
	public ATN getATN() { return _ATN; }

	public BlowMethodGrammar(TokenStream input) {
		super(input);
		_interp = new ParserATNSimulator(this,_ATN,_decisionToDFA,_sharedContextCache);
	}

	@SuppressWarnings("CheckReturnValue")
	public static class NameContext extends ParserRuleContext {
		public String nameStr;
		public int line;
		public Token STRING;
		public TerminalNode NAME() { return getToken(BlowMethodGrammar.NAME, 0); }
		public TerminalNode STRING() { return getToken(BlowMethodGrammar.STRING, 0); }
		public NameContext(ParserRuleContext parent, int invokingState) {
			super(parent, invokingState);
		}
		@Override public int getRuleIndex() { return RULE_name; }
		@Override
		public void enterRule(ParseTreeListener listener) {
			if ( listener instanceof BlowMethodGrammarListener ) ((BlowMethodGrammarListener)listener).enterName(this);
		}
		@Override
		public void exitRule(ParseTreeListener listener) {
			if ( listener instanceof BlowMethodGrammarListener ) ((BlowMethodGrammarListener)listener).exitName(this);
		}
		@Override
		public <T> T accept(ParseTreeVisitor<? extends T> visitor) {
			if ( visitor instanceof BlowMethodGrammarVisitor ) return ((BlowMethodGrammarVisitor<? extends T>)visitor).visitName(this);
			else return visitor.visitChildren(this);
		}
	}

	public final NameContext name() throws RecognitionException {
		NameContext _localctx = new NameContext(_ctx, getState());
		enterRule(_localctx, 0, RULE_name);
		try {
			enterOuterAlt(_localctx, 1);
			{
			setState(20);
			match(NAME);
			setState(21);
			((NameContext)_localctx).STRING = match(STRING);
			 ((NameContext)_localctx).nameStr =  ((NameContext)_localctx).STRING.getText(); ((NameContext)_localctx).line =  _localctx.start.getLine(); 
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
	public static class CutContext extends ParserRuleContext {
		public String cutVal;
		public Token BOOL_INT;
		public TerminalNode CUT() { return getToken(BlowMethodGrammar.CUT, 0); }
		public TerminalNode BOOL_INT() { return getToken(BlowMethodGrammar.BOOL_INT, 0); }
		public CutContext(ParserRuleContext parent, int invokingState) {
			super(parent, invokingState);
		}
		@Override public int getRuleIndex() { return RULE_cut; }
		@Override
		public void enterRule(ParseTreeListener listener) {
			if ( listener instanceof BlowMethodGrammarListener ) ((BlowMethodGrammarListener)listener).enterCut(this);
		}
		@Override
		public void exitRule(ParseTreeListener listener) {
			if ( listener instanceof BlowMethodGrammarListener ) ((BlowMethodGrammarListener)listener).exitCut(this);
		}
		@Override
		public <T> T accept(ParseTreeVisitor<? extends T> visitor) {
			if ( visitor instanceof BlowMethodGrammarVisitor ) return ((BlowMethodGrammarVisitor<? extends T>)visitor).visitCut(this);
			else return visitor.visitChildren(this);
		}
	}

	public final CutContext cut() throws RecognitionException {
		CutContext _localctx = new CutContext(_ctx, getState());
		enterRule(_localctx, 2, RULE_cut);
		try {
			enterOuterAlt(_localctx, 1);
			{
			setState(24);
			match(CUT);
			setState(25);
			((CutContext)_localctx).BOOL_INT = match(BOOL_INT);
			 ((CutContext)_localctx).cutVal =  ((CutContext)_localctx).BOOL_INT.getText(); 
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
	public static class StunContext extends ParserRuleContext {
		public String stunVal;
		public Token BOOL_INT;
		public TerminalNode STUN() { return getToken(BlowMethodGrammar.STUN, 0); }
		public TerminalNode BOOL_INT() { return getToken(BlowMethodGrammar.BOOL_INT, 0); }
		public StunContext(ParserRuleContext parent, int invokingState) {
			super(parent, invokingState);
		}
		@Override public int getRuleIndex() { return RULE_stun; }
		@Override
		public void enterRule(ParseTreeListener listener) {
			if ( listener instanceof BlowMethodGrammarListener ) ((BlowMethodGrammarListener)listener).enterStun(this);
		}
		@Override
		public void exitRule(ParseTreeListener listener) {
			if ( listener instanceof BlowMethodGrammarListener ) ((BlowMethodGrammarListener)listener).exitStun(this);
		}
		@Override
		public <T> T accept(ParseTreeVisitor<? extends T> visitor) {
			if ( visitor instanceof BlowMethodGrammarVisitor ) return ((BlowMethodGrammarVisitor<? extends T>)visitor).visitStun(this);
			else return visitor.visitChildren(this);
		}
	}

	public final StunContext stun() throws RecognitionException {
		StunContext _localctx = new StunContext(_ctx, getState());
		enterRule(_localctx, 4, RULE_stun);
		try {
			enterOuterAlt(_localctx, 1);
			{
			setState(28);
			match(STUN);
			setState(29);
			((StunContext)_localctx).BOOL_INT = match(BOOL_INT);
			 ((StunContext)_localctx).stunVal =  ((StunContext)_localctx).BOOL_INT.getText(); 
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
	public static class MissContext extends ParserRuleContext {
		public String missVal;
		public Token BOOL_INT;
		public TerminalNode MISS() { return getToken(BlowMethodGrammar.MISS, 0); }
		public TerminalNode BOOL_INT() { return getToken(BlowMethodGrammar.BOOL_INT, 0); }
		public MissContext(ParserRuleContext parent, int invokingState) {
			super(parent, invokingState);
		}
		@Override public int getRuleIndex() { return RULE_miss; }
		@Override
		public void enterRule(ParseTreeListener listener) {
			if ( listener instanceof BlowMethodGrammarListener ) ((BlowMethodGrammarListener)listener).enterMiss(this);
		}
		@Override
		public void exitRule(ParseTreeListener listener) {
			if ( listener instanceof BlowMethodGrammarListener ) ((BlowMethodGrammarListener)listener).exitMiss(this);
		}
		@Override
		public <T> T accept(ParseTreeVisitor<? extends T> visitor) {
			if ( visitor instanceof BlowMethodGrammarVisitor ) return ((BlowMethodGrammarVisitor<? extends T>)visitor).visitMiss(this);
			else return visitor.visitChildren(this);
		}
	}

	public final MissContext miss() throws RecognitionException {
		MissContext _localctx = new MissContext(_ctx, getState());
		enterRule(_localctx, 6, RULE_miss);
		try {
			enterOuterAlt(_localctx, 1);
			{
			setState(32);
			match(MISS);
			setState(33);
			((MissContext)_localctx).BOOL_INT = match(BOOL_INT);
			 ((MissContext)_localctx).missVal =  ((MissContext)_localctx).BOOL_INT.getText(); 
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
	public static class PhysContext extends ParserRuleContext {
		public String physVal;
		public Token BOOL_INT;
		public TerminalNode PHYS() { return getToken(BlowMethodGrammar.PHYS, 0); }
		public TerminalNode BOOL_INT() { return getToken(BlowMethodGrammar.BOOL_INT, 0); }
		public PhysContext(ParserRuleContext parent, int invokingState) {
			super(parent, invokingState);
		}
		@Override public int getRuleIndex() { return RULE_phys; }
		@Override
		public void enterRule(ParseTreeListener listener) {
			if ( listener instanceof BlowMethodGrammarListener ) ((BlowMethodGrammarListener)listener).enterPhys(this);
		}
		@Override
		public void exitRule(ParseTreeListener listener) {
			if ( listener instanceof BlowMethodGrammarListener ) ((BlowMethodGrammarListener)listener).exitPhys(this);
		}
		@Override
		public <T> T accept(ParseTreeVisitor<? extends T> visitor) {
			if ( visitor instanceof BlowMethodGrammarVisitor ) return ((BlowMethodGrammarVisitor<? extends T>)visitor).visitPhys(this);
			else return visitor.visitChildren(this);
		}
	}

	public final PhysContext phys() throws RecognitionException {
		PhysContext _localctx = new PhysContext(_ctx, getState());
		enterRule(_localctx, 8, RULE_phys);
		try {
			enterOuterAlt(_localctx, 1);
			{
			setState(36);
			match(PHYS);
			setState(37);
			((PhysContext)_localctx).BOOL_INT = match(BOOL_INT);
			 ((PhysContext)_localctx).physVal =  ((PhysContext)_localctx).BOOL_INT.getText(); 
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
	public static class MsgContext extends ParserRuleContext {
		public String msgStr;
		public Token STRING;
		public TerminalNode MSG() { return getToken(BlowMethodGrammar.MSG, 0); }
		public TerminalNode STRING() { return getToken(BlowMethodGrammar.STRING, 0); }
		public MsgContext(ParserRuleContext parent, int invokingState) {
			super(parent, invokingState);
		}
		@Override public int getRuleIndex() { return RULE_msg; }
		@Override
		public void enterRule(ParseTreeListener listener) {
			if ( listener instanceof BlowMethodGrammarListener ) ((BlowMethodGrammarListener)listener).enterMsg(this);
		}
		@Override
		public void exitRule(ParseTreeListener listener) {
			if ( listener instanceof BlowMethodGrammarListener ) ((BlowMethodGrammarListener)listener).exitMsg(this);
		}
		@Override
		public <T> T accept(ParseTreeVisitor<? extends T> visitor) {
			if ( visitor instanceof BlowMethodGrammarVisitor ) return ((BlowMethodGrammarVisitor<? extends T>)visitor).visitMsg(this);
			else return visitor.visitChildren(this);
		}
	}

	public final MsgContext msg() throws RecognitionException {
		MsgContext _localctx = new MsgContext(_ctx, getState());
		enterRule(_localctx, 10, RULE_msg);
		int _la;
		try {
			enterOuterAlt(_localctx, 1);
			{
			setState(40);
			match(MSG);
			setState(43);
			_errHandler.sync(this);
			_la = _input.LA(1);
			if (_la==STRING) {
				{
				setState(41);
				((MsgContext)_localctx).STRING = match(STRING);
				 ((MsgContext)_localctx).msgStr =  ((MsgContext)_localctx).STRING.getText(); 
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
	public static class ActContext extends ParserRuleContext {
		public String actStr;
		public Token STRING;
		public TerminalNode ACT() { return getToken(BlowMethodGrammar.ACT, 0); }
		public TerminalNode STRING() { return getToken(BlowMethodGrammar.STRING, 0); }
		public ActContext(ParserRuleContext parent, int invokingState) {
			super(parent, invokingState);
		}
		@Override public int getRuleIndex() { return RULE_act; }
		@Override
		public void enterRule(ParseTreeListener listener) {
			if ( listener instanceof BlowMethodGrammarListener ) ((BlowMethodGrammarListener)listener).enterAct(this);
		}
		@Override
		public void exitRule(ParseTreeListener listener) {
			if ( listener instanceof BlowMethodGrammarListener ) ((BlowMethodGrammarListener)listener).exitAct(this);
		}
		@Override
		public <T> T accept(ParseTreeVisitor<? extends T> visitor) {
			if ( visitor instanceof BlowMethodGrammarVisitor ) return ((BlowMethodGrammarVisitor<? extends T>)visitor).visitAct(this);
			else return visitor.visitChildren(this);
		}
	}

	public final ActContext act() throws RecognitionException {
		ActContext _localctx = new ActContext(_ctx, getState());
		enterRule(_localctx, 12, RULE_act);
		try {
			enterOuterAlt(_localctx, 1);
			{
			setState(45);
			match(ACT);
			setState(46);
			((ActContext)_localctx).STRING = match(STRING);
			 ((ActContext)_localctx).actStr =  ((ActContext)_localctx).STRING.getText(); 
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
	public static class DescContext extends ParserRuleContext {
		public String descStr;
		public Token STRING;
		public TerminalNode DESC() { return getToken(BlowMethodGrammar.DESC, 0); }
		public TerminalNode STRING() { return getToken(BlowMethodGrammar.STRING, 0); }
		public DescContext(ParserRuleContext parent, int invokingState) {
			super(parent, invokingState);
		}
		@Override public int getRuleIndex() { return RULE_desc; }
		@Override
		public void enterRule(ParseTreeListener listener) {
			if ( listener instanceof BlowMethodGrammarListener ) ((BlowMethodGrammarListener)listener).enterDesc(this);
		}
		@Override
		public void exitRule(ParseTreeListener listener) {
			if ( listener instanceof BlowMethodGrammarListener ) ((BlowMethodGrammarListener)listener).exitDesc(this);
		}
		@Override
		public <T> T accept(ParseTreeVisitor<? extends T> visitor) {
			if ( visitor instanceof BlowMethodGrammarVisitor ) return ((BlowMethodGrammarVisitor<? extends T>)visitor).visitDesc(this);
			else return visitor.visitChildren(this);
		}
	}

	public final DescContext desc() throws RecognitionException {
		DescContext _localctx = new DescContext(_ctx, getState());
		enterRule(_localctx, 14, RULE_desc);
		try {
			enterOuterAlt(_localctx, 1);
			{
			setState(49);
			match(DESC);
			setState(50);
			((DescContext)_localctx).STRING = match(STRING);
			 ((DescContext)_localctx).descStr =  ((DescContext)_localctx).STRING.getText(); 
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
	public static class BlowContext extends ParserRuleContext {
		public BlowMethodParseRecord record;
		public NameContext name;
		public CutContext cut;
		public StunContext stun;
		public MissContext miss;
		public PhysContext phys;
		public MsgContext msg;
		public ActContext act;
		public DescContext desc;
		public NameContext name() {
			return getRuleContext(NameContext.class,0);
		}
		public List<CutContext> cut() {
			return getRuleContexts(CutContext.class);
		}
		public CutContext cut(int i) {
			return getRuleContext(CutContext.class,i);
		}
		public List<StunContext> stun() {
			return getRuleContexts(StunContext.class);
		}
		public StunContext stun(int i) {
			return getRuleContext(StunContext.class,i);
		}
		public List<MissContext> miss() {
			return getRuleContexts(MissContext.class);
		}
		public MissContext miss(int i) {
			return getRuleContext(MissContext.class,i);
		}
		public List<PhysContext> phys() {
			return getRuleContexts(PhysContext.class);
		}
		public PhysContext phys(int i) {
			return getRuleContext(PhysContext.class,i);
		}
		public List<MsgContext> msg() {
			return getRuleContexts(MsgContext.class);
		}
		public MsgContext msg(int i) {
			return getRuleContext(MsgContext.class,i);
		}
		public List<ActContext> act() {
			return getRuleContexts(ActContext.class);
		}
		public ActContext act(int i) {
			return getRuleContext(ActContext.class,i);
		}
		public List<DescContext> desc() {
			return getRuleContexts(DescContext.class);
		}
		public DescContext desc(int i) {
			return getRuleContext(DescContext.class,i);
		}
		public BlowContext(ParserRuleContext parent, int invokingState) {
			super(parent, invokingState);
		}
		@Override public int getRuleIndex() { return RULE_blow; }
		@Override
		public void enterRule(ParseTreeListener listener) {
			if ( listener instanceof BlowMethodGrammarListener ) ((BlowMethodGrammarListener)listener).enterBlow(this);
		}
		@Override
		public void exitRule(ParseTreeListener listener) {
			if ( listener instanceof BlowMethodGrammarListener ) ((BlowMethodGrammarListener)listener).exitBlow(this);
		}
		@Override
		public <T> T accept(ParseTreeVisitor<? extends T> visitor) {
			if ( visitor instanceof BlowMethodGrammarVisitor ) return ((BlowMethodGrammarVisitor<? extends T>)visitor).visitBlow(this);
			else return visitor.visitChildren(this);
		}
	}

	public final BlowContext blow() throws RecognitionException {
		BlowContext _localctx = new BlowContext(_ctx, getState());
		enterRule(_localctx, 16, RULE_blow);

		            String nameInit = "";
		            String cutInit = null;
		            String stunInit = null;
		            String missInit = null;
		            String physInit = null;
		            String msgInit = "";
		            List<String> actInit = new ArrayList<>();
		            StringBuilder descInit = new StringBuilder();
		            int line = 0;
		        
		int _la;
		try {
			enterOuterAlt(_localctx, 1);
			{
			setState(53);
			((BlowContext)_localctx).name = name();
			 line     = ((BlowContext)_localctx).name.line; nameInit = ((BlowContext)_localctx).name.nameStr; 
			setState(78);
			_errHandler.sync(this);
			_la = _input.LA(1);
			while ((((_la) & ~0x3f) == 0 && ((1L << _la) & 508L) != 0)) {
				{
				setState(76);
				_errHandler.sync(this);
				switch (_input.LA(1)) {
				case CUT:
					{
					setState(55);
					((BlowContext)_localctx).cut = cut();
					 cutInit  = ((BlowContext)_localctx).cut.cutVal; 
					}
					break;
				case STUN:
					{
					setState(58);
					((BlowContext)_localctx).stun = stun();
					 stunInit = ((BlowContext)_localctx).stun.stunVal; 
					}
					break;
				case MISS:
					{
					setState(61);
					((BlowContext)_localctx).miss = miss();
					 missInit = ((BlowContext)_localctx).miss.missVal; 
					}
					break;
				case PHYS:
					{
					setState(64);
					((BlowContext)_localctx).phys = phys();
					 physInit = ((BlowContext)_localctx).phys.physVal; 
					}
					break;
				case MSG:
					{
					setState(67);
					((BlowContext)_localctx).msg = msg();
					 msgInit  = ((BlowContext)_localctx).msg.msgStr; 
					}
					break;
				case ACT:
					{
					setState(70);
					((BlowContext)_localctx).act = act();
					 actInit.add(((BlowContext)_localctx).act.actStr); 
					}
					break;
				case DESC:
					{
					setState(73);
					((BlowContext)_localctx).desc = desc();
					 descInit.append(((BlowContext)_localctx).desc.descStr); 
					}
					break;
				default:
					throw new NoViableAltException(this);
				}
				}
				setState(80);
				_errHandler.sync(this);
				_la = _input.LA(1);
			}
			}
			_ctx.stop = _input.LT(-1);

			            ((BlowContext)_localctx).record =  new BlowMethodParseRecord(nameInit,
			                cutInit, stunInit, missInit, physInit,
			                msgInit, actInit, descInit.toString(), line);
			        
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
		public List<BlowMethodParseRecord> records;
		public BlowContext blow;
		public TerminalNode EOF() { return getToken(BlowMethodGrammar.EOF, 0); }
		public List<BlowContext> blow() {
			return getRuleContexts(BlowContext.class);
		}
		public BlowContext blow(int i) {
			return getRuleContext(BlowContext.class,i);
		}
		public FileContext(ParserRuleContext parent, int invokingState) {
			super(parent, invokingState);
		}
		@Override public int getRuleIndex() { return RULE_file; }
		@Override
		public void enterRule(ParseTreeListener listener) {
			if ( listener instanceof BlowMethodGrammarListener ) ((BlowMethodGrammarListener)listener).enterFile(this);
		}
		@Override
		public void exitRule(ParseTreeListener listener) {
			if ( listener instanceof BlowMethodGrammarListener ) ((BlowMethodGrammarListener)listener).exitFile(this);
		}
		@Override
		public <T> T accept(ParseTreeVisitor<? extends T> visitor) {
			if ( visitor instanceof BlowMethodGrammarVisitor ) return ((BlowMethodGrammarVisitor<? extends T>)visitor).visitFile(this);
			else return visitor.visitChildren(this);
		}
	}

	public final FileContext file() throws RecognitionException {
		FileContext _localctx = new FileContext(_ctx, getState());
		enterRule(_localctx, 18, RULE_file);

		            ((FileContext)_localctx).records =  new ArrayList<>();
		        
		int _la;
		try {
			enterOuterAlt(_localctx, 1);
			{
			setState(86);
			_errHandler.sync(this);
			_la = _input.LA(1);
			while (_la==NAME) {
				{
				{
				setState(81);
				((FileContext)_localctx).blow = blow();
				 _localctx.records.add(((FileContext)_localctx).blow.record); 
				}
				}
				setState(88);
				_errHandler.sync(this);
				_la = _input.LA(1);
			}
			setState(89);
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
		"\u0004\u0001\u000f\\\u0002\u0000\u0007\u0000\u0002\u0001\u0007\u0001\u0002"+
		"\u0002\u0007\u0002\u0002\u0003\u0007\u0003\u0002\u0004\u0007\u0004\u0002"+
		"\u0005\u0007\u0005\u0002\u0006\u0007\u0006\u0002\u0007\u0007\u0007\u0002"+
		"\b\u0007\b\u0002\t\u0007\t\u0001\u0000\u0001\u0000\u0001\u0000\u0001\u0000"+
		"\u0001\u0001\u0001\u0001\u0001\u0001\u0001\u0001\u0001\u0002\u0001\u0002"+
		"\u0001\u0002\u0001\u0002\u0001\u0003\u0001\u0003\u0001\u0003\u0001\u0003"+
		"\u0001\u0004\u0001\u0004\u0001\u0004\u0001\u0004\u0001\u0005\u0001\u0005"+
		"\u0001\u0005\u0003\u0005,\b\u0005\u0001\u0006\u0001\u0006\u0001\u0006"+
		"\u0001\u0006\u0001\u0007\u0001\u0007\u0001\u0007\u0001\u0007\u0001\b\u0001"+
		"\b\u0001\b\u0001\b\u0001\b\u0001\b\u0001\b\u0001\b\u0001\b\u0001\b\u0001"+
		"\b\u0001\b\u0001\b\u0001\b\u0001\b\u0001\b\u0001\b\u0001\b\u0001\b\u0001"+
		"\b\u0001\b\u0001\b\u0001\b\u0005\bM\b\b\n\b\f\bP\t\b\u0001\t\u0001\t\u0001"+
		"\t\u0005\tU\b\t\n\t\f\tX\t\t\u0001\t\u0001\t\u0001\t\u0000\u0000\n\u0000"+
		"\u0002\u0004\u0006\b\n\f\u000e\u0010\u0012\u0000\u0000Z\u0000\u0014\u0001"+
		"\u0000\u0000\u0000\u0002\u0018\u0001\u0000\u0000\u0000\u0004\u001c\u0001"+
		"\u0000\u0000\u0000\u0006 \u0001\u0000\u0000\u0000\b$\u0001\u0000\u0000"+
		"\u0000\n(\u0001\u0000\u0000\u0000\f-\u0001\u0000\u0000\u0000\u000e1\u0001"+
		"\u0000\u0000\u0000\u00105\u0001\u0000\u0000\u0000\u0012V\u0001\u0000\u0000"+
		"\u0000\u0014\u0015\u0005\u0001\u0000\u0000\u0015\u0016\u0005\u000e\u0000"+
		"\u0000\u0016\u0017\u0006\u0000\uffff\uffff\u0000\u0017\u0001\u0001\u0000"+
		"\u0000\u0000\u0018\u0019\u0005\u0002\u0000\u0000\u0019\u001a\u0005\f\u0000"+
		"\u0000\u001a\u001b\u0006\u0001\uffff\uffff\u0000\u001b\u0003\u0001\u0000"+
		"\u0000\u0000\u001c\u001d\u0005\u0003\u0000\u0000\u001d\u001e\u0005\f\u0000"+
		"\u0000\u001e\u001f\u0006\u0002\uffff\uffff\u0000\u001f\u0005\u0001\u0000"+
		"\u0000\u0000 !\u0005\u0004\u0000\u0000!\"\u0005\f\u0000\u0000\"#\u0006"+
		"\u0003\uffff\uffff\u0000#\u0007\u0001\u0000\u0000\u0000$%\u0005\u0005"+
		"\u0000\u0000%&\u0005\f\u0000\u0000&\'\u0006\u0004\uffff\uffff\u0000\'"+
		"\t\u0001\u0000\u0000\u0000(+\u0005\u0006\u0000\u0000)*\u0005\u000e\u0000"+
		"\u0000*,\u0006\u0005\uffff\uffff\u0000+)\u0001\u0000\u0000\u0000+,\u0001"+
		"\u0000\u0000\u0000,\u000b\u0001\u0000\u0000\u0000-.\u0005\u0007\u0000"+
		"\u0000./\u0005\u000e\u0000\u0000/0\u0006\u0006\uffff\uffff\u00000\r\u0001"+
		"\u0000\u0000\u000012\u0005\b\u0000\u000023\u0005\u000e\u0000\u000034\u0006"+
		"\u0007\uffff\uffff\u00004\u000f\u0001\u0000\u0000\u000056\u0003\u0000"+
		"\u0000\u00006N\u0006\b\uffff\uffff\u000078\u0003\u0002\u0001\u000089\u0006"+
		"\b\uffff\uffff\u00009M\u0001\u0000\u0000\u0000:;\u0003\u0004\u0002\u0000"+
		";<\u0006\b\uffff\uffff\u0000<M\u0001\u0000\u0000\u0000=>\u0003\u0006\u0003"+
		"\u0000>?\u0006\b\uffff\uffff\u0000?M\u0001\u0000\u0000\u0000@A\u0003\b"+
		"\u0004\u0000AB\u0006\b\uffff\uffff\u0000BM\u0001\u0000\u0000\u0000CD\u0003"+
		"\n\u0005\u0000DE\u0006\b\uffff\uffff\u0000EM\u0001\u0000\u0000\u0000F"+
		"G\u0003\f\u0006\u0000GH\u0006\b\uffff\uffff\u0000HM\u0001\u0000\u0000"+
		"\u0000IJ\u0003\u000e\u0007\u0000JK\u0006\b\uffff\uffff\u0000KM\u0001\u0000"+
		"\u0000\u0000L7\u0001\u0000\u0000\u0000L:\u0001\u0000\u0000\u0000L=\u0001"+
		"\u0000\u0000\u0000L@\u0001\u0000\u0000\u0000LC\u0001\u0000\u0000\u0000"+
		"LF\u0001\u0000\u0000\u0000LI\u0001\u0000\u0000\u0000MP\u0001\u0000\u0000"+
		"\u0000NL\u0001\u0000\u0000\u0000NO\u0001\u0000\u0000\u0000O\u0011\u0001"+
		"\u0000\u0000\u0000PN\u0001\u0000\u0000\u0000QR\u0003\u0010\b\u0000RS\u0006"+
		"\t\uffff\uffff\u0000SU\u0001\u0000\u0000\u0000TQ\u0001\u0000\u0000\u0000"+
		"UX\u0001\u0000\u0000\u0000VT\u0001\u0000\u0000\u0000VW\u0001\u0000\u0000"+
		"\u0000WY\u0001\u0000\u0000\u0000XV\u0001\u0000\u0000\u0000YZ\u0005\u0000"+
		"\u0000\u0001Z\u0013\u0001\u0000\u0000\u0000\u0004+LNV";
	public static final ATN _ATN =
		new ATNDeserializer().deserialize(_serializedATN.toCharArray());
	static {
		_decisionToDFA = new DFA[_ATN.getNumberOfDecisions()];
		for (int i = 0; i < _ATN.getNumberOfDecisions(); i++) {
			_decisionToDFA[i] = new DFA(_ATN.getDecisionState(i), i);
		}
	}
}
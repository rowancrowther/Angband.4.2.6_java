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

// Generated from ActivationsGrammar.g4 by ANTLR 4.13.2
package uk.co.jackoftradesltd.backend.parser.grammars.activations;

import org.antlr.v4.runtime.*;
import org.antlr.v4.runtime.atn.ATN;
import org.antlr.v4.runtime.atn.ATNDeserializer;
import org.antlr.v4.runtime.atn.ParserATNSimulator;
import org.antlr.v4.runtime.atn.PredictionContextCache;
import org.antlr.v4.runtime.dfa.DFA;
import org.antlr.v4.runtime.tree.ParseTreeListener;
import org.antlr.v4.runtime.tree.ParseTreeVisitor;
import org.antlr.v4.runtime.tree.TerminalNode;
import uk.co.jackoftradesltd.backend.parser.activation.ActivationParseRecord;
import uk.co.jackoftradesltd.backend.parser.grammars.Directive;

import java.util.ArrayList;
import java.util.List;

@SuppressWarnings({"all", "warnings", "unchecked", "unused", "cast", "CheckReturnValue", "this-escape"})
public class ActivationsGrammar extends Parser {
	static { RuntimeMetaData.checkVersion("4.13.2", RuntimeMetaData.VERSION); }

	protected static final DFA[] _decisionToDFA;
	protected static final PredictionContextCache _sharedContextCache =
		new PredictionContextCache();
	public static final int
		NAME=1, AIM=2, LEVEL=3, POWER=4, MSG=5, DESC=6, EFFECT=7, DICE=8, EXPR=9, 
		EFFECT_YX=10, INTEGER=11, COLON=12, COMMENT=13, INDENT=14, EOL=15, EXPR_LETTER=16, 
		LETTER_COLON=17, LETTER_EOL=18, EXPR_EXPR=19, EXPR_COLON=20, EXPR_EXPR_EOL=21, 
		CODE=22, EXPR_EOL=23, TYPE=24, EFFECT_TYPE_EOL=25, EFFECT_TYPE_COLON=26, 
		SUBTYPE=27, EFFECT_SUBTYPE_EOL=28, EFFECT_SUBTYPE_COLON=29, RADIUS=30, 
		EFFECT_RADIUS_EOL=31, EFFECT_RADIUS_COLON=32, OTHER=33, EFFECT_OTHER_EOL=34, 
		NAME_STRING=35, DESC_STRING=36;
	public static final int
		RULE_name = 0, RULE_aim = 1, RULE_level = 2, RULE_power = 3, RULE_effect = 4, 
		RULE_dice = 5, RULE_expr = 6, RULE_desc = 7, RULE_msg = 8, RULE_effectYX = 9, 
		RULE_activation = 10, RULE_file = 11;
	private static String[] makeRuleNames() {
		return new String[] {
			"name", "aim", "level", "power", "effect", "dice", "expr", "desc", "msg", 
			"effectYX", "activation", "file"
		};
	}
	public static final String[] ruleNames = makeRuleNames();

	private static String[] makeLiteralNames() {
		return new String[] {
			null, "'name:'", "'aim:'", "'level:'", "'power:'", "'msg:'", "'desc:'", 
			"'effect:'", "'dice:'", "'expr:'", "'effect-yx:'"
		};
	}
	private static final String[] _LITERAL_NAMES = makeLiteralNames();
	private static String[] makeSymbolicNames() {
		return new String[] {
			null, "NAME", "AIM", "LEVEL", "POWER", "MSG", "DESC", "EFFECT", "DICE", 
			"EXPR", "EFFECT_YX", "INTEGER", "COLON", "COMMENT", "INDENT", "EOL", 
			"EXPR_LETTER", "LETTER_COLON", "LETTER_EOL", "EXPR_EXPR", "EXPR_COLON", 
			"EXPR_EXPR_EOL", "CODE", "EXPR_EOL", "TYPE", "EFFECT_TYPE_EOL", "EFFECT_TYPE_COLON", 
			"SUBTYPE", "EFFECT_SUBTYPE_EOL", "EFFECT_SUBTYPE_COLON", "RADIUS", "EFFECT_RADIUS_EOL", 
			"EFFECT_RADIUS_COLON", "OTHER", "EFFECT_OTHER_EOL", "NAME_STRING", "DESC_STRING"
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
	public String getGrammarFileName() { return "ActivationsGrammar.g4"; }

	@Override
	public String[] getRuleNames() { return ruleNames; }

	@Override
	public String getSerializedATN() { return _serializedATN; }

	@Override
	public ATN getATN() { return _ATN; }

	public ActivationsGrammar(TokenStream input) {
		super(input);
		_interp = new ParserATNSimulator(this,_ATN,_decisionToDFA,_sharedContextCache);
	}

	@SuppressWarnings("CheckReturnValue")
	public static class NameContext extends ParserRuleContext {
		public Directive directive;
		public Token v;
		public TerminalNode NAME() { return getToken(ActivationsGrammar.NAME, 0); }
		public TerminalNode NAME_STRING() { return getToken(ActivationsGrammar.NAME_STRING, 0); }
		public NameContext(ParserRuleContext parent, int invokingState) {
			super(parent, invokingState);
		}
		@Override public int getRuleIndex() { return RULE_name; }
		@Override
		public void enterRule(ParseTreeListener listener) {
			if ( listener instanceof ActivationsGrammarListener ) ((ActivationsGrammarListener)listener).enterName(this);
		}
		@Override
		public void exitRule(ParseTreeListener listener) {
			if ( listener instanceof ActivationsGrammarListener ) ((ActivationsGrammarListener)listener).exitName(this);
		}
		@Override
		public <T> T accept(ParseTreeVisitor<? extends T> visitor) {
			if ( visitor instanceof ActivationsGrammarVisitor ) return ((ActivationsGrammarVisitor<? extends T>)visitor).visitName(this);
			else return visitor.visitChildren(this);
		}
	}

	public final NameContext name() throws RecognitionException {
		NameContext _localctx = new NameContext(_ctx, getState());
		enterRule(_localctx, 0, RULE_name);
		try {
			enterOuterAlt(_localctx, 1);
			{
			setState(24);
			match(NAME);
			setState(25);
			((NameContext)_localctx).v = match(NAME_STRING);
			 
			                String value = ((NameContext)_localctx).v.getText();
			                List<String> values = new ArrayList<>();
			                values.add(value);
			                ((NameContext)_localctx).directive =  new Directive("name", values, _localctx.start.getLine());
			            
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
	public static class AimContext extends ParserRuleContext {
		public Directive directive;
		public Token v;
		public TerminalNode AIM() { return getToken(ActivationsGrammar.AIM, 0); }
		public TerminalNode INTEGER() { return getToken(ActivationsGrammar.INTEGER, 0); }
		public AimContext(ParserRuleContext parent, int invokingState) {
			super(parent, invokingState);
		}
		@Override public int getRuleIndex() { return RULE_aim; }
		@Override
		public void enterRule(ParseTreeListener listener) {
			if ( listener instanceof ActivationsGrammarListener ) ((ActivationsGrammarListener)listener).enterAim(this);
		}
		@Override
		public void exitRule(ParseTreeListener listener) {
			if ( listener instanceof ActivationsGrammarListener ) ((ActivationsGrammarListener)listener).exitAim(this);
		}
		@Override
		public <T> T accept(ParseTreeVisitor<? extends T> visitor) {
			if ( visitor instanceof ActivationsGrammarVisitor ) return ((ActivationsGrammarVisitor<? extends T>)visitor).visitAim(this);
			else return visitor.visitChildren(this);
		}
	}

	public final AimContext aim() throws RecognitionException {
		AimContext _localctx = new AimContext(_ctx, getState());
		enterRule(_localctx, 2, RULE_aim);
		try {
			enterOuterAlt(_localctx, 1);
			{
			setState(28);
			match(AIM);
			setState(29);
			((AimContext)_localctx).v = match(INTEGER);
			 
			                String value = ((AimContext)_localctx).v.getText();
			                List<String> values = new ArrayList<>();
			                values.add(value);
			                ((AimContext)_localctx).directive =  new Directive("aim", values, _localctx.start.getLine());
			            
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
	public static class LevelContext extends ParserRuleContext {
		public Directive directive;
		public Token v;
		public TerminalNode LEVEL() { return getToken(ActivationsGrammar.LEVEL, 0); }
		public TerminalNode INTEGER() { return getToken(ActivationsGrammar.INTEGER, 0); }
		public LevelContext(ParserRuleContext parent, int invokingState) {
			super(parent, invokingState);
		}
		@Override public int getRuleIndex() { return RULE_level; }
		@Override
		public void enterRule(ParseTreeListener listener) {
			if ( listener instanceof ActivationsGrammarListener ) ((ActivationsGrammarListener)listener).enterLevel(this);
		}
		@Override
		public void exitRule(ParseTreeListener listener) {
			if ( listener instanceof ActivationsGrammarListener ) ((ActivationsGrammarListener)listener).exitLevel(this);
		}
		@Override
		public <T> T accept(ParseTreeVisitor<? extends T> visitor) {
			if ( visitor instanceof ActivationsGrammarVisitor ) return ((ActivationsGrammarVisitor<? extends T>)visitor).visitLevel(this);
			else return visitor.visitChildren(this);
		}
	}

	public final LevelContext level() throws RecognitionException {
		LevelContext _localctx = new LevelContext(_ctx, getState());
		enterRule(_localctx, 4, RULE_level);
		try {
			enterOuterAlt(_localctx, 1);
			{
			setState(32);
			match(LEVEL);
			setState(33);
			((LevelContext)_localctx).v = match(INTEGER);
			 
			                String value = ((LevelContext)_localctx).v.getText();
			                List<String> values = new ArrayList<>();
			                values.add(value);
			                ((LevelContext)_localctx).directive =  new Directive("level", values, _localctx.start.getLine());
			            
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
	public static class PowerContext extends ParserRuleContext {
		public Directive directive;
		public Token v;
		public TerminalNode POWER() { return getToken(ActivationsGrammar.POWER, 0); }
		public TerminalNode INTEGER() { return getToken(ActivationsGrammar.INTEGER, 0); }
		public PowerContext(ParserRuleContext parent, int invokingState) {
			super(parent, invokingState);
		}
		@Override public int getRuleIndex() { return RULE_power; }
		@Override
		public void enterRule(ParseTreeListener listener) {
			if ( listener instanceof ActivationsGrammarListener ) ((ActivationsGrammarListener)listener).enterPower(this);
		}
		@Override
		public void exitRule(ParseTreeListener listener) {
			if ( listener instanceof ActivationsGrammarListener ) ((ActivationsGrammarListener)listener).exitPower(this);
		}
		@Override
		public <T> T accept(ParseTreeVisitor<? extends T> visitor) {
			if ( visitor instanceof ActivationsGrammarVisitor ) return ((ActivationsGrammarVisitor<? extends T>)visitor).visitPower(this);
			else return visitor.visitChildren(this);
		}
	}

	public final PowerContext power() throws RecognitionException {
		PowerContext _localctx = new PowerContext(_ctx, getState());
		enterRule(_localctx, 6, RULE_power);
		try {
			enterOuterAlt(_localctx, 1);
			{
			setState(36);
			match(POWER);
			setState(37);
			((PowerContext)_localctx).v = match(INTEGER);
			 
			                String value = ((PowerContext)_localctx).v.getText();
			                List<String> values = new ArrayList<>();
			                values.add(value);
			                ((PowerContext)_localctx).directive =  new Directive("power", values, _localctx.start.getLine());
			            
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
	public static class EffectContext extends ParserRuleContext {
		public Directive directive;
		public Token e1;
		public Token e2;
		public Token e3;
		public Token e4;
		public TerminalNode EFFECT() { return getToken(ActivationsGrammar.EFFECT, 0); }
		public TerminalNode TYPE() { return getToken(ActivationsGrammar.TYPE, 0); }
		public TerminalNode EFFECT_TYPE_COLON() { return getToken(ActivationsGrammar.EFFECT_TYPE_COLON, 0); }
		public TerminalNode SUBTYPE() { return getToken(ActivationsGrammar.SUBTYPE, 0); }
		public TerminalNode EFFECT_SUBTYPE_COLON() { return getToken(ActivationsGrammar.EFFECT_SUBTYPE_COLON, 0); }
		public TerminalNode RADIUS() { return getToken(ActivationsGrammar.RADIUS, 0); }
		public TerminalNode EFFECT_RADIUS_COLON() { return getToken(ActivationsGrammar.EFFECT_RADIUS_COLON, 0); }
		public TerminalNode OTHER() { return getToken(ActivationsGrammar.OTHER, 0); }
		public EffectContext(ParserRuleContext parent, int invokingState) {
			super(parent, invokingState);
		}
		@Override public int getRuleIndex() { return RULE_effect; }
		@Override
		public void enterRule(ParseTreeListener listener) {
			if ( listener instanceof ActivationsGrammarListener ) ((ActivationsGrammarListener)listener).enterEffect(this);
		}
		@Override
		public void exitRule(ParseTreeListener listener) {
			if ( listener instanceof ActivationsGrammarListener ) ((ActivationsGrammarListener)listener).exitEffect(this);
		}
		@Override
		public <T> T accept(ParseTreeVisitor<? extends T> visitor) {
			if ( visitor instanceof ActivationsGrammarVisitor ) return ((ActivationsGrammarVisitor<? extends T>)visitor).visitEffect(this);
			else return visitor.visitChildren(this);
		}
	}

	public final EffectContext effect() throws RecognitionException {
		EffectContext _localctx = new EffectContext(_ctx, getState());
		enterRule(_localctx, 8, RULE_effect);

		            List<String> values = new ArrayList<>();
		        
		int _la;
		try {
			enterOuterAlt(_localctx, 1);
			{
			setState(40);
			match(EFFECT);
			setState(41);
			((EffectContext)_localctx).e1 = match(TYPE);

			                values.add(((EffectContext)_localctx).e1.getText());
			            
			setState(56);
			_errHandler.sync(this);
			_la = _input.LA(1);
			if (_la==EFFECT_TYPE_COLON) {
				{
				setState(43);
				match(EFFECT_TYPE_COLON);
				setState(44);
				((EffectContext)_localctx).e2 = match(SUBTYPE);

				                values.add(((EffectContext)_localctx).e2.getText());
				            
				setState(54);
				_errHandler.sync(this);
				_la = _input.LA(1);
				if (_la==EFFECT_SUBTYPE_COLON) {
					{
					setState(46);
					match(EFFECT_SUBTYPE_COLON);
					setState(47);
					((EffectContext)_localctx).e3 = match(RADIUS);

					                values.add(((EffectContext)_localctx).e3.getText());
					            
					setState(52);
					_errHandler.sync(this);
					_la = _input.LA(1);
					if (_la==EFFECT_RADIUS_COLON) {
						{
						setState(49);
						match(EFFECT_RADIUS_COLON);
						setState(50);
						((EffectContext)_localctx).e4 = match(OTHER);

						                values.add(((EffectContext)_localctx).e4.getText());
						            
						}
					}

					}
				}

				}
			}


			                ((EffectContext)_localctx).directive =  new Directive("effect", values, _localctx.start.getLine());
			            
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
	public static class DiceContext extends ParserRuleContext {
		public Directive directive;
		public Token v;
		public TerminalNode DICE() { return getToken(ActivationsGrammar.DICE, 0); }
		public TerminalNode DESC_STRING() { return getToken(ActivationsGrammar.DESC_STRING, 0); }
		public DiceContext(ParserRuleContext parent, int invokingState) {
			super(parent, invokingState);
		}
		@Override public int getRuleIndex() { return RULE_dice; }
		@Override
		public void enterRule(ParseTreeListener listener) {
			if ( listener instanceof ActivationsGrammarListener ) ((ActivationsGrammarListener)listener).enterDice(this);
		}
		@Override
		public void exitRule(ParseTreeListener listener) {
			if ( listener instanceof ActivationsGrammarListener ) ((ActivationsGrammarListener)listener).exitDice(this);
		}
		@Override
		public <T> T accept(ParseTreeVisitor<? extends T> visitor) {
			if ( visitor instanceof ActivationsGrammarVisitor ) return ((ActivationsGrammarVisitor<? extends T>)visitor).visitDice(this);
			else return visitor.visitChildren(this);
		}
	}

	public final DiceContext dice() throws RecognitionException {
		DiceContext _localctx = new DiceContext(_ctx, getState());
		enterRule(_localctx, 10, RULE_dice);
		try {
			enterOuterAlt(_localctx, 1);
			{
			setState(60);
			match(DICE);
			setState(61);
			((DiceContext)_localctx).v = match(DESC_STRING);

			                String value = ((DiceContext)_localctx).v.getText();
			                List<String> values = new ArrayList<>();
			                values.add(value);
			                ((DiceContext)_localctx).directive =  new Directive("dice", values, _localctx.start.getLine());
			            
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
	public static class ExprContext extends ParserRuleContext {
		public Directive directive;
		public Token l;
		public Token e;
		public Token v;
		public TerminalNode EXPR() { return getToken(ActivationsGrammar.EXPR, 0); }
		public TerminalNode LETTER_COLON() { return getToken(ActivationsGrammar.LETTER_COLON, 0); }
		public TerminalNode EXPR_COLON() { return getToken(ActivationsGrammar.EXPR_COLON, 0); }
		public TerminalNode EXPR_LETTER() { return getToken(ActivationsGrammar.EXPR_LETTER, 0); }
		public TerminalNode EXPR_EXPR() { return getToken(ActivationsGrammar.EXPR_EXPR, 0); }
		public TerminalNode CODE() { return getToken(ActivationsGrammar.CODE, 0); }
		public ExprContext(ParserRuleContext parent, int invokingState) {
			super(parent, invokingState);
		}
		@Override public int getRuleIndex() { return RULE_expr; }
		@Override
		public void enterRule(ParseTreeListener listener) {
			if ( listener instanceof ActivationsGrammarListener ) ((ActivationsGrammarListener)listener).enterExpr(this);
		}
		@Override
		public void exitRule(ParseTreeListener listener) {
			if ( listener instanceof ActivationsGrammarListener ) ((ActivationsGrammarListener)listener).exitExpr(this);
		}
		@Override
		public <T> T accept(ParseTreeVisitor<? extends T> visitor) {
			if ( visitor instanceof ActivationsGrammarVisitor ) return ((ActivationsGrammarVisitor<? extends T>)visitor).visitExpr(this);
			else return visitor.visitChildren(this);
		}
	}

	public final ExprContext expr() throws RecognitionException {
		ExprContext _localctx = new ExprContext(_ctx, getState());
		enterRule(_localctx, 12, RULE_expr);

		            List<String> values = new ArrayList<>();
		        
		try {
			enterOuterAlt(_localctx, 1);
			{
			setState(64);
			match(EXPR);
			setState(65);
			((ExprContext)_localctx).l = match(EXPR_LETTER);
			setState(66);
			match(LETTER_COLON);
			setState(67);
			((ExprContext)_localctx).e = match(EXPR_EXPR);
			setState(68);
			match(EXPR_COLON);
			setState(69);
			((ExprContext)_localctx).v = match(CODE);

			                values.add(((ExprContext)_localctx).l.getText());
			                values.add(((ExprContext)_localctx).e.getText());
			                values.add(((ExprContext)_localctx).v.getText());
			                
			                ((ExprContext)_localctx).directive =  new Directive("expr", values, _localctx.start.getLine());
			            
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
		public Directive directive;
		public Token v;
		public TerminalNode DESC() { return getToken(ActivationsGrammar.DESC, 0); }
		public TerminalNode DESC_STRING() { return getToken(ActivationsGrammar.DESC_STRING, 0); }
		public DescContext(ParserRuleContext parent, int invokingState) {
			super(parent, invokingState);
		}
		@Override public int getRuleIndex() { return RULE_desc; }
		@Override
		public void enterRule(ParseTreeListener listener) {
			if ( listener instanceof ActivationsGrammarListener ) ((ActivationsGrammarListener)listener).enterDesc(this);
		}
		@Override
		public void exitRule(ParseTreeListener listener) {
			if ( listener instanceof ActivationsGrammarListener ) ((ActivationsGrammarListener)listener).exitDesc(this);
		}
		@Override
		public <T> T accept(ParseTreeVisitor<? extends T> visitor) {
			if ( visitor instanceof ActivationsGrammarVisitor ) return ((ActivationsGrammarVisitor<? extends T>)visitor).visitDesc(this);
			else return visitor.visitChildren(this);
		}
	}

	public final DescContext desc() throws RecognitionException {
		DescContext _localctx = new DescContext(_ctx, getState());
		enterRule(_localctx, 14, RULE_desc);
		try {
			enterOuterAlt(_localctx, 1);
			{
			setState(72);
			match(DESC);
			setState(73);
			((DescContext)_localctx).v = match(DESC_STRING);

			                String value = ((DescContext)_localctx).v.getText();
			                List<String> values = new ArrayList<>();
			                values.add(value);
			                ((DescContext)_localctx).directive =  new Directive("desc", values, _localctx.start.getLine());
			            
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
		public Directive directive;
		public Token v;
		public TerminalNode MSG() { return getToken(ActivationsGrammar.MSG, 0); }
		public TerminalNode DESC_STRING() { return getToken(ActivationsGrammar.DESC_STRING, 0); }
		public MsgContext(ParserRuleContext parent, int invokingState) {
			super(parent, invokingState);
		}
		@Override public int getRuleIndex() { return RULE_msg; }
		@Override
		public void enterRule(ParseTreeListener listener) {
			if ( listener instanceof ActivationsGrammarListener ) ((ActivationsGrammarListener)listener).enterMsg(this);
		}
		@Override
		public void exitRule(ParseTreeListener listener) {
			if ( listener instanceof ActivationsGrammarListener ) ((ActivationsGrammarListener)listener).exitMsg(this);
		}
		@Override
		public <T> T accept(ParseTreeVisitor<? extends T> visitor) {
			if ( visitor instanceof ActivationsGrammarVisitor ) return ((ActivationsGrammarVisitor<? extends T>)visitor).visitMsg(this);
			else return visitor.visitChildren(this);
		}
	}

	public final MsgContext msg() throws RecognitionException {
		MsgContext _localctx = new MsgContext(_ctx, getState());
		enterRule(_localctx, 16, RULE_msg);
		try {
			enterOuterAlt(_localctx, 1);
			{
			setState(76);
			match(MSG);
			setState(77);
			((MsgContext)_localctx).v = match(DESC_STRING);
			 
			                String value = ((MsgContext)_localctx).v.getText();
			                List<String> values = new ArrayList<>();
			                values.add(value);
			                ((MsgContext)_localctx).directive =  new Directive("msg", values, _localctx.start.getLine());
			            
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
	public static class EffectYXContext extends ParserRuleContext {
		public Directive directive;
		public Token y;
		public Token x;
		public TerminalNode EFFECT_YX() { return getToken(ActivationsGrammar.EFFECT_YX, 0); }
		public TerminalNode COLON() { return getToken(ActivationsGrammar.COLON, 0); }
		public List<TerminalNode> INTEGER() { return getTokens(ActivationsGrammar.INTEGER); }
		public TerminalNode INTEGER(int i) {
			return getToken(ActivationsGrammar.INTEGER, i);
		}
		public EffectYXContext(ParserRuleContext parent, int invokingState) {
			super(parent, invokingState);
		}
		@Override public int getRuleIndex() { return RULE_effectYX; }
		@Override
		public void enterRule(ParseTreeListener listener) {
			if ( listener instanceof ActivationsGrammarListener ) ((ActivationsGrammarListener)listener).enterEffectYX(this);
		}
		@Override
		public void exitRule(ParseTreeListener listener) {
			if ( listener instanceof ActivationsGrammarListener ) ((ActivationsGrammarListener)listener).exitEffectYX(this);
		}
		@Override
		public <T> T accept(ParseTreeVisitor<? extends T> visitor) {
			if ( visitor instanceof ActivationsGrammarVisitor ) return ((ActivationsGrammarVisitor<? extends T>)visitor).visitEffectYX(this);
			else return visitor.visitChildren(this);
		}
	}

	public final EffectYXContext effectYX() throws RecognitionException {
		EffectYXContext _localctx = new EffectYXContext(_ctx, getState());
		enterRule(_localctx, 18, RULE_effectYX);
		try {
			enterOuterAlt(_localctx, 1);
			{
			setState(80);
			match(EFFECT_YX);
			setState(81);
			((EffectYXContext)_localctx).y = match(INTEGER);
			setState(82);
			match(COLON);
			setState(83);
			((EffectYXContext)_localctx).x = match(INTEGER);

			                List<String> values = new ArrayList<>();
			                String yValue = ((EffectYXContext)_localctx).y.getText();
			                values.add(yValue);
			                String xValue = ((EffectYXContext)_localctx).x.getText();
			                values.add(xValue);
			                ((EffectYXContext)_localctx).directive =  new Directive("effect-yx", values, _localctx.start.getLine());
			            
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
	public static class ActivationContext extends ParserRuleContext {
		public ActivationParseRecord activationRecord;
		public NameContext name;
		public AimContext aim;
		public LevelContext level;
		public PowerContext power;
		public MsgContext msg;
		public EffectContext effect;
		public EffectYXContext effectYX;
		public DiceContext dice;
		public ExprContext expr;
		public DescContext desc;
		public NameContext name() {
			return getRuleContext(NameContext.class,0);
		}
		public List<AimContext> aim() {
			return getRuleContexts(AimContext.class);
		}
		public AimContext aim(int i) {
			return getRuleContext(AimContext.class,i);
		}
		public List<LevelContext> level() {
			return getRuleContexts(LevelContext.class);
		}
		public LevelContext level(int i) {
			return getRuleContext(LevelContext.class,i);
		}
		public List<PowerContext> power() {
			return getRuleContexts(PowerContext.class);
		}
		public PowerContext power(int i) {
			return getRuleContext(PowerContext.class,i);
		}
		public List<MsgContext> msg() {
			return getRuleContexts(MsgContext.class);
		}
		public MsgContext msg(int i) {
			return getRuleContext(MsgContext.class,i);
		}
		public List<EffectContext> effect() {
			return getRuleContexts(EffectContext.class);
		}
		public EffectContext effect(int i) {
			return getRuleContext(EffectContext.class,i);
		}
		public List<EffectYXContext> effectYX() {
			return getRuleContexts(EffectYXContext.class);
		}
		public EffectYXContext effectYX(int i) {
			return getRuleContext(EffectYXContext.class,i);
		}
		public List<DiceContext> dice() {
			return getRuleContexts(DiceContext.class);
		}
		public DiceContext dice(int i) {
			return getRuleContext(DiceContext.class,i);
		}
		public List<ExprContext> expr() {
			return getRuleContexts(ExprContext.class);
		}
		public ExprContext expr(int i) {
			return getRuleContext(ExprContext.class,i);
		}
		public List<DescContext> desc() {
			return getRuleContexts(DescContext.class);
		}
		public DescContext desc(int i) {
			return getRuleContext(DescContext.class,i);
		}
		public ActivationContext(ParserRuleContext parent, int invokingState) {
			super(parent, invokingState);
		}
		@Override public int getRuleIndex() { return RULE_activation; }
		@Override
		public void enterRule(ParseTreeListener listener) {
			if ( listener instanceof ActivationsGrammarListener ) ((ActivationsGrammarListener)listener).enterActivation(this);
		}
		@Override
		public void exitRule(ParseTreeListener listener) {
			if ( listener instanceof ActivationsGrammarListener ) ((ActivationsGrammarListener)listener).exitActivation(this);
		}
		@Override
		public <T> T accept(ParseTreeVisitor<? extends T> visitor) {
			if ( visitor instanceof ActivationsGrammarVisitor ) return ((ActivationsGrammarVisitor<? extends T>)visitor).visitActivation(this);
			else return visitor.visitChildren(this);
		}
	}

	public final ActivationContext activation() throws RecognitionException {
		ActivationContext _localctx = new ActivationContext(_ctx, getState());
		enterRule(_localctx, 20, RULE_activation);

		            List<Directive> directives = new ArrayList<>();
		        
		int _la;
		try {
			enterOuterAlt(_localctx, 1);
			{
			setState(86);
			((ActivationContext)_localctx).name = name();
			 directives.add(((ActivationContext)_localctx).name.directive); 
			setState(117);
			_errHandler.sync(this);
			_la = _input.LA(1);
			while ((((_la) & ~0x3f) == 0 && ((1L << _la) & 2044L) != 0)) {
				{
				setState(115);
				_errHandler.sync(this);
				switch (_input.LA(1)) {
				case AIM:
					{
					setState(88);
					((ActivationContext)_localctx).aim = aim();
					 directives.add(((ActivationContext)_localctx).aim.directive); 
					}
					break;
				case LEVEL:
					{
					setState(91);
					((ActivationContext)_localctx).level = level();
					 directives.add(((ActivationContext)_localctx).level.directive); 
					}
					break;
				case POWER:
					{
					setState(94);
					((ActivationContext)_localctx).power = power();
					 directives.add(((ActivationContext)_localctx).power.directive); 
					}
					break;
				case MSG:
					{
					setState(97);
					((ActivationContext)_localctx).msg = msg();
					 directives.add(((ActivationContext)_localctx).msg.directive); 
					}
					break;
				case EFFECT:
					{
					setState(100);
					((ActivationContext)_localctx).effect = effect();
					 directives.add(((ActivationContext)_localctx).effect.directive); 
					}
					break;
				case EFFECT_YX:
					{
					setState(103);
					((ActivationContext)_localctx).effectYX = effectYX();
					 directives.add(((ActivationContext)_localctx).effectYX.directive); 
					}
					break;
				case DICE:
					{
					setState(106);
					((ActivationContext)_localctx).dice = dice();
					 directives.add(((ActivationContext)_localctx).dice.directive); 
					}
					break;
				case EXPR:
					{
					setState(109);
					((ActivationContext)_localctx).expr = expr();
					 directives.add(((ActivationContext)_localctx).expr.directive); 
					}
					break;
				case DESC:
					{
					setState(112);
					((ActivationContext)_localctx).desc = desc();
					 directives.add(((ActivationContext)_localctx).desc.directive); 
					}
					break;
				default:
					throw new NoViableAltException(this);
				}
				}
				setState(119);
				_errHandler.sync(this);
				_la = _input.LA(1);
			}
			}
			_ctx.stop = _input.LT(-1);

			            ((ActivationContext)_localctx).activationRecord = 
			                new ActivationParseRecord(directives);
			        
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
		public List<ActivationParseRecord> records;
		public ActivationContext activation;
		public TerminalNode EOF() { return getToken(ActivationsGrammar.EOF, 0); }
		public List<ActivationContext> activation() {
			return getRuleContexts(ActivationContext.class);
		}
		public ActivationContext activation(int i) {
			return getRuleContext(ActivationContext.class,i);
		}
		public FileContext(ParserRuleContext parent, int invokingState) {
			super(parent, invokingState);
		}
		@Override public int getRuleIndex() { return RULE_file; }
		@Override
		public void enterRule(ParseTreeListener listener) {
			if ( listener instanceof ActivationsGrammarListener ) ((ActivationsGrammarListener)listener).enterFile(this);
		}
		@Override
		public void exitRule(ParseTreeListener listener) {
			if ( listener instanceof ActivationsGrammarListener ) ((ActivationsGrammarListener)listener).exitFile(this);
		}
		@Override
		public <T> T accept(ParseTreeVisitor<? extends T> visitor) {
			if ( visitor instanceof ActivationsGrammarVisitor ) return ((ActivationsGrammarVisitor<? extends T>)visitor).visitFile(this);
			else return visitor.visitChildren(this);
		}
	}

	public final FileContext file() throws RecognitionException {
		FileContext _localctx = new FileContext(_ctx, getState());
		enterRule(_localctx, 22, RULE_file);
		int _la;
		try {
			enterOuterAlt(_localctx, 1);
			{

			                ((FileContext)_localctx).records =  new ArrayList<>();
			            
			setState(126);
			_errHandler.sync(this);
			_la = _input.LA(1);
			while (_la==NAME) {
				{
				{
				setState(121);
				((FileContext)_localctx).activation = activation();

				                _localctx.records.add(((FileContext)_localctx).activation.activationRecord);
				            
				}
				}
				setState(128);
				_errHandler.sync(this);
				_la = _input.LA(1);
			}
			setState(129);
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
		"\u0004\u0001$\u0084\u0002\u0000\u0007\u0000\u0002\u0001\u0007\u0001\u0002"+
		"\u0002\u0007\u0002\u0002\u0003\u0007\u0003\u0002\u0004\u0007\u0004\u0002"+
		"\u0005\u0007\u0005\u0002\u0006\u0007\u0006\u0002\u0007\u0007\u0007\u0002"+
		"\b\u0007\b\u0002\t\u0007\t\u0002\n\u0007\n\u0002\u000b\u0007\u000b\u0001"+
		"\u0000\u0001\u0000\u0001\u0000\u0001\u0000\u0001\u0001\u0001\u0001\u0001"+
		"\u0001\u0001\u0001\u0001\u0002\u0001\u0002\u0001\u0002\u0001\u0002\u0001"+
		"\u0003\u0001\u0003\u0001\u0003\u0001\u0003\u0001\u0004\u0001\u0004\u0001"+
		"\u0004\u0001\u0004\u0001\u0004\u0001\u0004\u0001\u0004\u0001\u0004\u0001"+
		"\u0004\u0001\u0004\u0001\u0004\u0001\u0004\u0003\u00045\b\u0004\u0003"+
		"\u00047\b\u0004\u0003\u00049\b\u0004\u0001\u0004\u0001\u0004\u0001\u0005"+
		"\u0001\u0005\u0001\u0005\u0001\u0005\u0001\u0006\u0001\u0006\u0001\u0006"+
		"\u0001\u0006\u0001\u0006\u0001\u0006\u0001\u0006\u0001\u0006\u0001\u0007"+
		"\u0001\u0007\u0001\u0007\u0001\u0007\u0001\b\u0001\b\u0001\b\u0001\b\u0001"+
		"\t\u0001\t\u0001\t\u0001\t\u0001\t\u0001\t\u0001\n\u0001\n\u0001\n\u0001"+
		"\n\u0001\n\u0001\n\u0001\n\u0001\n\u0001\n\u0001\n\u0001\n\u0001\n\u0001"+
		"\n\u0001\n\u0001\n\u0001\n\u0001\n\u0001\n\u0001\n\u0001\n\u0001\n\u0001"+
		"\n\u0001\n\u0001\n\u0001\n\u0001\n\u0001\n\u0001\n\u0001\n\u0005\nt\b"+
		"\n\n\n\f\nw\t\n\u0001\u000b\u0001\u000b\u0001\u000b\u0001\u000b\u0005"+
		"\u000b}\b\u000b\n\u000b\f\u000b\u0080\t\u000b\u0001\u000b\u0001\u000b"+
		"\u0001\u000b\u0000\u0000\f\u0000\u0002\u0004\u0006\b\n\f\u000e\u0010\u0012"+
		"\u0014\u0016\u0000\u0000\u0084\u0000\u0018\u0001\u0000\u0000\u0000\u0002"+
		"\u001c\u0001\u0000\u0000\u0000\u0004 \u0001\u0000\u0000\u0000\u0006$\u0001"+
		"\u0000\u0000\u0000\b(\u0001\u0000\u0000\u0000\n<\u0001\u0000\u0000\u0000"+
		"\f@\u0001\u0000\u0000\u0000\u000eH\u0001\u0000\u0000\u0000\u0010L\u0001"+
		"\u0000\u0000\u0000\u0012P\u0001\u0000\u0000\u0000\u0014V\u0001\u0000\u0000"+
		"\u0000\u0016x\u0001\u0000\u0000\u0000\u0018\u0019\u0005\u0001\u0000\u0000"+
		"\u0019\u001a\u0005#\u0000\u0000\u001a\u001b\u0006\u0000\uffff\uffff\u0000"+
		"\u001b\u0001\u0001\u0000\u0000\u0000\u001c\u001d\u0005\u0002\u0000\u0000"+
		"\u001d\u001e\u0005\u000b\u0000\u0000\u001e\u001f\u0006\u0001\uffff\uffff"+
		"\u0000\u001f\u0003\u0001\u0000\u0000\u0000 !\u0005\u0003\u0000\u0000!"+
		"\"\u0005\u000b\u0000\u0000\"#\u0006\u0002\uffff\uffff\u0000#\u0005\u0001"+
		"\u0000\u0000\u0000$%\u0005\u0004\u0000\u0000%&\u0005\u000b\u0000\u0000"+
		"&\'\u0006\u0003\uffff\uffff\u0000\'\u0007\u0001\u0000\u0000\u0000()\u0005"+
		"\u0007\u0000\u0000)*\u0005\u0018\u0000\u0000*8\u0006\u0004\uffff\uffff"+
		"\u0000+,\u0005\u001a\u0000\u0000,-\u0005\u001b\u0000\u0000-6\u0006\u0004"+
		"\uffff\uffff\u0000./\u0005\u001d\u0000\u0000/0\u0005\u001e\u0000\u0000"+
		"04\u0006\u0004\uffff\uffff\u000012\u0005 \u0000\u000023\u0005!\u0000\u0000"+
		"35\u0006\u0004\uffff\uffff\u000041\u0001\u0000\u0000\u000045\u0001\u0000"+
		"\u0000\u000057\u0001\u0000\u0000\u00006.\u0001\u0000\u0000\u000067\u0001"+
		"\u0000\u0000\u000079\u0001\u0000\u0000\u00008+\u0001\u0000\u0000\u0000"+
		"89\u0001\u0000\u0000\u00009:\u0001\u0000\u0000\u0000:;\u0006\u0004\uffff"+
		"\uffff\u0000;\t\u0001\u0000\u0000\u0000<=\u0005\b\u0000\u0000=>\u0005"+
		"$\u0000\u0000>?\u0006\u0005\uffff\uffff\u0000?\u000b\u0001\u0000\u0000"+
		"\u0000@A\u0005\t\u0000\u0000AB\u0005\u0010\u0000\u0000BC\u0005\u0011\u0000"+
		"\u0000CD\u0005\u0013\u0000\u0000DE\u0005\u0014\u0000\u0000EF\u0005\u0016"+
		"\u0000\u0000FG\u0006\u0006\uffff\uffff\u0000G\r\u0001\u0000\u0000\u0000"+
		"HI\u0005\u0006\u0000\u0000IJ\u0005$\u0000\u0000JK\u0006\u0007\uffff\uffff"+
		"\u0000K\u000f\u0001\u0000\u0000\u0000LM\u0005\u0005\u0000\u0000MN\u0005"+
		"$\u0000\u0000NO\u0006\b\uffff\uffff\u0000O\u0011\u0001\u0000\u0000\u0000"+
		"PQ\u0005\n\u0000\u0000QR\u0005\u000b\u0000\u0000RS\u0005\f\u0000\u0000"+
		"ST\u0005\u000b\u0000\u0000TU\u0006\t\uffff\uffff\u0000U\u0013\u0001\u0000"+
		"\u0000\u0000VW\u0003\u0000\u0000\u0000Wu\u0006\n\uffff\uffff\u0000XY\u0003"+
		"\u0002\u0001\u0000YZ\u0006\n\uffff\uffff\u0000Zt\u0001\u0000\u0000\u0000"+
		"[\\\u0003\u0004\u0002\u0000\\]\u0006\n\uffff\uffff\u0000]t\u0001\u0000"+
		"\u0000\u0000^_\u0003\u0006\u0003\u0000_`\u0006\n\uffff\uffff\u0000`t\u0001"+
		"\u0000\u0000\u0000ab\u0003\u0010\b\u0000bc\u0006\n\uffff\uffff\u0000c"+
		"t\u0001\u0000\u0000\u0000de\u0003\b\u0004\u0000ef\u0006\n\uffff\uffff"+
		"\u0000ft\u0001\u0000\u0000\u0000gh\u0003\u0012\t\u0000hi\u0006\n\uffff"+
		"\uffff\u0000it\u0001\u0000\u0000\u0000jk\u0003\n\u0005\u0000kl\u0006\n"+
		"\uffff\uffff\u0000lt\u0001\u0000\u0000\u0000mn\u0003\f\u0006\u0000no\u0006"+
		"\n\uffff\uffff\u0000ot\u0001\u0000\u0000\u0000pq\u0003\u000e\u0007\u0000"+
		"qr\u0006\n\uffff\uffff\u0000rt\u0001\u0000\u0000\u0000sX\u0001\u0000\u0000"+
		"\u0000s[\u0001\u0000\u0000\u0000s^\u0001\u0000\u0000\u0000sa\u0001\u0000"+
		"\u0000\u0000sd\u0001\u0000\u0000\u0000sg\u0001\u0000\u0000\u0000sj\u0001"+
		"\u0000\u0000\u0000sm\u0001\u0000\u0000\u0000sp\u0001\u0000\u0000\u0000"+
		"tw\u0001\u0000\u0000\u0000us\u0001\u0000\u0000\u0000uv\u0001\u0000\u0000"+
		"\u0000v\u0015\u0001\u0000\u0000\u0000wu\u0001\u0000\u0000\u0000x~\u0006"+
		"\u000b\uffff\uffff\u0000yz\u0003\u0014\n\u0000z{\u0006\u000b\uffff\uffff"+
		"\u0000{}\u0001\u0000\u0000\u0000|y\u0001\u0000\u0000\u0000}\u0080\u0001"+
		"\u0000\u0000\u0000~|\u0001\u0000\u0000\u0000~\u007f\u0001\u0000\u0000"+
		"\u0000\u007f\u0081\u0001\u0000\u0000\u0000\u0080~\u0001\u0000\u0000\u0000"+
		"\u0081\u0082\u0005\u0000\u0000\u0001\u0082\u0017\u0001\u0000\u0000\u0000"+
		"\u0006468su~";
	public static final ATN _ATN =
		new ATNDeserializer().deserialize(_serializedATN.toCharArray());
	static {
		_decisionToDFA = new DFA[_ATN.getNumberOfDecisions()];
		for (int i = 0; i < _ATN.getNumberOfDecisions(); i++) {
			_decisionToDFA[i] = new DFA(_ATN.getDecisionState(i), i);
		}
	}
}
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

// Generated from ObjectBaseGrammar.g4 by ANTLR 4.13.2
package uk.co.jackoftradesltd.backend.parser.grammars.objectbase;

import org.antlr.v4.runtime.*;
import org.antlr.v4.runtime.atn.ATN;
import org.antlr.v4.runtime.atn.ATNDeserializer;
import org.antlr.v4.runtime.atn.ParserATNSimulator;
import org.antlr.v4.runtime.atn.PredictionContextCache;
import org.antlr.v4.runtime.dfa.DFA;
import org.antlr.v4.runtime.tree.ParseTreeListener;
import org.antlr.v4.runtime.tree.ParseTreeVisitor;
import org.antlr.v4.runtime.tree.TerminalNode;
import uk.co.jackoftradesltd.backend.parser.objectbase.ObjectBaseParseRecord;

import java.util.ArrayList;
import java.util.List;

@SuppressWarnings({"all", "warnings", "unchecked", "unused", "cast", "CheckReturnValue", "this-escape"})
public class ObjectBaseGrammar extends Parser {
	static { RuntimeMetaData.checkVersion("4.13.2", RuntimeMetaData.VERSION); }

	protected static final DFA[] _decisionToDFA;
	protected static final PredictionContextCache _sharedContextCache =
		new PredictionContextCache();
	public static final int
		DEFAULT_MAX_STACK=1, DEFAULT_BREAK_CHANCE=2, NAME=3, GRAPHICS=4, BREAK=5, 
		MAX_STACK=6, FLAGS=7, INTEGER=8, COMMENT=9, INDENT=10, EOL=11, T_VAL=12, 
		T_VAL_COLON=13, NAME_EOL=14, STRING=15, STRING_EOL=16, FLAG=17, FLAG_OR=18, 
		FLAG_EOL=19;
	public static final int
		RULE_default_value = 0, RULE_name = 1, RULE_graphics = 2, RULE_break_chance = 3, 
		RULE_max_stack = 4, RULE_flags = 5, RULE_object_base = 6, RULE_file = 7;
	private static String[] makeRuleNames() {
		return new String[] {
			"default_value", "name", "graphics", "break_chance", "max_stack", "flags", 
			"object_base", "file"
		};
	}
	public static final String[] ruleNames = makeRuleNames();

	private static String[] makeLiteralNames() {
		return new String[] {
			null, "'default:max-stack:'", "'default:break-chance:'", "'name:'", "'graphics:'", 
			"'break:'", "'max-stack:'", "'flags:'", null, null, null, null, null, 
			"':'"
		};
	}
	private static final String[] _LITERAL_NAMES = makeLiteralNames();
	private static String[] makeSymbolicNames() {
		return new String[] {
			null, "DEFAULT_MAX_STACK", "DEFAULT_BREAK_CHANCE", "NAME", "GRAPHICS", 
			"BREAK", "MAX_STACK", "FLAGS", "INTEGER", "COMMENT", "INDENT", "EOL", 
			"T_VAL", "T_VAL_COLON", "NAME_EOL", "STRING", "STRING_EOL", "FLAG", "FLAG_OR", 
			"FLAG_EOL"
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
	public String getGrammarFileName() { return "ObjectBaseGrammar.g4"; }

	@Override
	public String[] getRuleNames() { return ruleNames; }

	@Override
	public String getSerializedATN() { return _serializedATN; }

	@Override
	public ATN getATN() { return _ATN; }

	public ObjectBaseGrammar(TokenStream input) {
		super(input);
		_interp = new ParserATNSimulator(this,_ATN,_decisionToDFA,_sharedContextCache);
	}

	@SuppressWarnings("CheckReturnValue")
	public static class Default_valueContext extends ParserRuleContext {
		public String maxStackNum;
		public String breakChanceNum;
		public Token val1;
		public Token val2;
		public TerminalNode DEFAULT_BREAK_CHANCE() { return getToken(ObjectBaseGrammar.DEFAULT_BREAK_CHANCE, 0); }
		public TerminalNode INTEGER() { return getToken(ObjectBaseGrammar.INTEGER, 0); }
		public TerminalNode DEFAULT_MAX_STACK() { return getToken(ObjectBaseGrammar.DEFAULT_MAX_STACK, 0); }
		public Default_valueContext(ParserRuleContext parent, int invokingState) {
			super(parent, invokingState);
		}
		@Override public int getRuleIndex() { return RULE_default_value; }
		@Override
		public void enterRule(ParseTreeListener listener) {
			if ( listener instanceof ObjectBaseGrammarListener ) ((ObjectBaseGrammarListener)listener).enterDefault_value(this);
		}
		@Override
		public void exitRule(ParseTreeListener listener) {
			if ( listener instanceof ObjectBaseGrammarListener ) ((ObjectBaseGrammarListener)listener).exitDefault_value(this);
		}
		@Override
		public <T> T accept(ParseTreeVisitor<? extends T> visitor) {
			if ( visitor instanceof ObjectBaseGrammarVisitor ) return ((ObjectBaseGrammarVisitor<? extends T>)visitor).visitDefault_value(this);
			else return visitor.visitChildren(this);
		}
	}

	public final Default_valueContext default_value() throws RecognitionException {
		Default_valueContext _localctx = new Default_valueContext(_ctx, getState());
		enterRule(_localctx, 0, RULE_default_value);

		            ((Default_valueContext)_localctx).maxStackNum =  "";
		            ((Default_valueContext)_localctx).breakChanceNum =  "";
		        
		try {
			setState(22);
			_errHandler.sync(this);
			switch (_input.LA(1)) {
			case DEFAULT_BREAK_CHANCE:
				enterOuterAlt(_localctx, 1);
				{
				setState(16);
				match(DEFAULT_BREAK_CHANCE);
				setState(17);
				((Default_valueContext)_localctx).val1 = match(INTEGER);

				                ((Default_valueContext)_localctx).breakChanceNum =  ((Default_valueContext)_localctx).val1.getText();
				            
				}
				break;
			case DEFAULT_MAX_STACK:
				enterOuterAlt(_localctx, 2);
				{
				setState(19);
				match(DEFAULT_MAX_STACK);
				setState(20);
				((Default_valueContext)_localctx).val2 = match(INTEGER);

				                ((Default_valueContext)_localctx).maxStackNum =  ((Default_valueContext)_localctx).val2.getText();
				            
				}
				break;
			default:
				throw new NoViableAltException(this);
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
	public static class NameContext extends ParserRuleContext {
		public String tValue;
		public String nameStr;
		public int lineNo;
		public Token tval1;
		public Token nameIn;
		public Token tval2;
		public TerminalNode NAME() { return getToken(ObjectBaseGrammar.NAME, 0); }
		public TerminalNode T_VAL_COLON() { return getToken(ObjectBaseGrammar.T_VAL_COLON, 0); }
		public TerminalNode T_VAL() { return getToken(ObjectBaseGrammar.T_VAL, 0); }
		public TerminalNode STRING() { return getToken(ObjectBaseGrammar.STRING, 0); }
		public TerminalNode NAME_EOL() { return getToken(ObjectBaseGrammar.NAME_EOL, 0); }
		public NameContext(ParserRuleContext parent, int invokingState) {
			super(parent, invokingState);
		}
		@Override public int getRuleIndex() { return RULE_name; }
		@Override
		public void enterRule(ParseTreeListener listener) {
			if ( listener instanceof ObjectBaseGrammarListener ) ((ObjectBaseGrammarListener)listener).enterName(this);
		}
		@Override
		public void exitRule(ParseTreeListener listener) {
			if ( listener instanceof ObjectBaseGrammarListener ) ((ObjectBaseGrammarListener)listener).exitName(this);
		}
		@Override
		public <T> T accept(ParseTreeVisitor<? extends T> visitor) {
			if ( visitor instanceof ObjectBaseGrammarVisitor ) return ((ObjectBaseGrammarVisitor<? extends T>)visitor).visitName(this);
			else return visitor.visitChildren(this);
		}
	}

	public final NameContext name() throws RecognitionException {
		NameContext _localctx = new NameContext(_ctx, getState());
		enterRule(_localctx, 2, RULE_name);
		int _la;
		try {
			setState(36);
			_errHandler.sync(this);
			switch ( getInterpreter().adaptivePredict(_input,2,_ctx) ) {
			case 1:
				enterOuterAlt(_localctx, 1);
				{
				{
				setState(24);
				match(NAME);
				setState(25);
				((NameContext)_localctx).tval1 = match(T_VAL);
				setState(26);
				match(T_VAL_COLON);
				setState(27);
				((NameContext)_localctx).nameIn = match(STRING);
				}

				                ((NameContext)_localctx).tValue =  ((NameContext)_localctx).tval1.getText();
				                ((NameContext)_localctx).nameStr =  ((NameContext)_localctx).nameIn.getText();
				                ((NameContext)_localctx).lineNo =  _localctx.start.getLine();
				            
				}
				break;
			case 2:
				enterOuterAlt(_localctx, 2);
				{
				{
				setState(30);
				match(NAME);
				setState(31);
				((NameContext)_localctx).tval2 = match(T_VAL);
				setState(33);
				_errHandler.sync(this);
				_la = _input.LA(1);
				if (_la==NAME_EOL) {
					{
					setState(32);
					match(NAME_EOL);
					}
				}

				}

				                ((NameContext)_localctx).tValue =  ((NameContext)_localctx).tval2.getText();
				                ((NameContext)_localctx).nameStr =  "";
				                ((NameContext)_localctx).lineNo =  _localctx.start.getLine();
				            
				}
				break;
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
	public static class GraphicsContext extends ParserRuleContext {
		public String colour;
		public Token STRING;
		public TerminalNode GRAPHICS() { return getToken(ObjectBaseGrammar.GRAPHICS, 0); }
		public TerminalNode STRING() { return getToken(ObjectBaseGrammar.STRING, 0); }
		public GraphicsContext(ParserRuleContext parent, int invokingState) {
			super(parent, invokingState);
		}
		@Override public int getRuleIndex() { return RULE_graphics; }
		@Override
		public void enterRule(ParseTreeListener listener) {
			if ( listener instanceof ObjectBaseGrammarListener ) ((ObjectBaseGrammarListener)listener).enterGraphics(this);
		}
		@Override
		public void exitRule(ParseTreeListener listener) {
			if ( listener instanceof ObjectBaseGrammarListener ) ((ObjectBaseGrammarListener)listener).exitGraphics(this);
		}
		@Override
		public <T> T accept(ParseTreeVisitor<? extends T> visitor) {
			if ( visitor instanceof ObjectBaseGrammarVisitor ) return ((ObjectBaseGrammarVisitor<? extends T>)visitor).visitGraphics(this);
			else return visitor.visitChildren(this);
		}
	}

	public final GraphicsContext graphics() throws RecognitionException {
		GraphicsContext _localctx = new GraphicsContext(_ctx, getState());
		enterRule(_localctx, 4, RULE_graphics);
		try {
			enterOuterAlt(_localctx, 1);
			{
			setState(38);
			match(GRAPHICS);
			setState(39);
			((GraphicsContext)_localctx).STRING = match(STRING);
			 ((GraphicsContext)_localctx).colour =  ((GraphicsContext)_localctx).STRING.getText(); 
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
	public static class Break_chanceContext extends ParserRuleContext {
		public String breakChance;
		public Token INTEGER;
		public TerminalNode BREAK() { return getToken(ObjectBaseGrammar.BREAK, 0); }
		public TerminalNode INTEGER() { return getToken(ObjectBaseGrammar.INTEGER, 0); }
		public Break_chanceContext(ParserRuleContext parent, int invokingState) {
			super(parent, invokingState);
		}
		@Override public int getRuleIndex() { return RULE_break_chance; }
		@Override
		public void enterRule(ParseTreeListener listener) {
			if ( listener instanceof ObjectBaseGrammarListener ) ((ObjectBaseGrammarListener)listener).enterBreak_chance(this);
		}
		@Override
		public void exitRule(ParseTreeListener listener) {
			if ( listener instanceof ObjectBaseGrammarListener ) ((ObjectBaseGrammarListener)listener).exitBreak_chance(this);
		}
		@Override
		public <T> T accept(ParseTreeVisitor<? extends T> visitor) {
			if ( visitor instanceof ObjectBaseGrammarVisitor ) return ((ObjectBaseGrammarVisitor<? extends T>)visitor).visitBreak_chance(this);
			else return visitor.visitChildren(this);
		}
	}

	public final Break_chanceContext break_chance() throws RecognitionException {
		Break_chanceContext _localctx = new Break_chanceContext(_ctx, getState());
		enterRule(_localctx, 6, RULE_break_chance);
		try {
			enterOuterAlt(_localctx, 1);
			{
			setState(42);
			match(BREAK);
			setState(43);
			((Break_chanceContext)_localctx).INTEGER = match(INTEGER);

			                ((Break_chanceContext)_localctx).breakChance =  ((Break_chanceContext)_localctx).INTEGER.getText();
			            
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
	public static class Max_stackContext extends ParserRuleContext {
		public String maxStack;
		public Token INTEGER;
		public TerminalNode MAX_STACK() { return getToken(ObjectBaseGrammar.MAX_STACK, 0); }
		public TerminalNode INTEGER() { return getToken(ObjectBaseGrammar.INTEGER, 0); }
		public Max_stackContext(ParserRuleContext parent, int invokingState) {
			super(parent, invokingState);
		}
		@Override public int getRuleIndex() { return RULE_max_stack; }
		@Override
		public void enterRule(ParseTreeListener listener) {
			if ( listener instanceof ObjectBaseGrammarListener ) ((ObjectBaseGrammarListener)listener).enterMax_stack(this);
		}
		@Override
		public void exitRule(ParseTreeListener listener) {
			if ( listener instanceof ObjectBaseGrammarListener ) ((ObjectBaseGrammarListener)listener).exitMax_stack(this);
		}
		@Override
		public <T> T accept(ParseTreeVisitor<? extends T> visitor) {
			if ( visitor instanceof ObjectBaseGrammarVisitor ) return ((ObjectBaseGrammarVisitor<? extends T>)visitor).visitMax_stack(this);
			else return visitor.visitChildren(this);
		}
	}

	public final Max_stackContext max_stack() throws RecognitionException {
		Max_stackContext _localctx = new Max_stackContext(_ctx, getState());
		enterRule(_localctx, 8, RULE_max_stack);
		try {
			enterOuterAlt(_localctx, 1);
			{
			setState(46);
			match(MAX_STACK);
			setState(47);
			((Max_stackContext)_localctx).INTEGER = match(INTEGER);

			                ((Max_stackContext)_localctx).maxStack =  ((Max_stackContext)_localctx).INTEGER.getText();
			            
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
	public static class FlagsContext extends ParserRuleContext {
		public List<String> flagsList;
		public Token flag1;
		public Token flag2;
		public TerminalNode FLAGS() { return getToken(ObjectBaseGrammar.FLAGS, 0); }
		public List<TerminalNode> FLAG() { return getTokens(ObjectBaseGrammar.FLAG); }
		public TerminalNode FLAG(int i) {
			return getToken(ObjectBaseGrammar.FLAG, i);
		}
		public List<TerminalNode> FLAG_OR() { return getTokens(ObjectBaseGrammar.FLAG_OR); }
		public TerminalNode FLAG_OR(int i) {
			return getToken(ObjectBaseGrammar.FLAG_OR, i);
		}
		public FlagsContext(ParserRuleContext parent, int invokingState) {
			super(parent, invokingState);
		}
		@Override public int getRuleIndex() { return RULE_flags; }
		@Override
		public void enterRule(ParseTreeListener listener) {
			if ( listener instanceof ObjectBaseGrammarListener ) ((ObjectBaseGrammarListener)listener).enterFlags(this);
		}
		@Override
		public void exitRule(ParseTreeListener listener) {
			if ( listener instanceof ObjectBaseGrammarListener ) ((ObjectBaseGrammarListener)listener).exitFlags(this);
		}
		@Override
		public <T> T accept(ParseTreeVisitor<? extends T> visitor) {
			if ( visitor instanceof ObjectBaseGrammarVisitor ) return ((ObjectBaseGrammarVisitor<? extends T>)visitor).visitFlags(this);
			else return visitor.visitChildren(this);
		}
	}

	public final FlagsContext flags() throws RecognitionException {
		FlagsContext _localctx = new FlagsContext(_ctx, getState());
		enterRule(_localctx, 10, RULE_flags);

		            ((FlagsContext)_localctx).flagsList =  new ArrayList<>();
		        
		int _la;
		try {
			int _alt;
			enterOuterAlt(_localctx, 1);
			{
			setState(50);
			match(FLAGS);
			setState(58);
			_errHandler.sync(this);
			switch ( getInterpreter().adaptivePredict(_input,4,_ctx) ) {
			case 1:
				{
				setState(52); 
				_errHandler.sync(this);
				_alt = 1;
				do {
					switch (_alt) {
					case 1:
						{
						{
						setState(51);
						match(FLAG_OR);
						}
						}
						break;
					default:
						throw new NoViableAltException(this);
					}
					setState(54); 
					_errHandler.sync(this);
					_alt = getInterpreter().adaptivePredict(_input,3,_ctx);
				} while ( _alt!=2 && _alt!=org.antlr.v4.runtime.atn.ATN.INVALID_ALT_NUMBER );
				}
				break;
			case 2:
				{
				setState(56);
				((FlagsContext)_localctx).flag1 = match(FLAG);

				                _localctx.flagsList.add(((FlagsContext)_localctx).flag1.getText());
				            
				}
				break;
			}
			setState(71);
			_errHandler.sync(this);
			_la = _input.LA(1);
			while (_la==FLAG_OR) {
				{
				{
				setState(61); 
				_errHandler.sync(this);
				_alt = 1;
				do {
					switch (_alt) {
					case 1:
						{
						{
						setState(60);
						match(FLAG_OR);
						}
						}
						break;
					default:
						throw new NoViableAltException(this);
					}
					setState(63); 
					_errHandler.sync(this);
					_alt = getInterpreter().adaptivePredict(_input,5,_ctx);
				} while ( _alt!=2 && _alt!=org.antlr.v4.runtime.atn.ATN.INVALID_ALT_NUMBER );
				setState(67);
				_errHandler.sync(this);
				_la = _input.LA(1);
				if (_la==FLAG) {
					{
					setState(65);
					((FlagsContext)_localctx).flag2 = match(FLAG);

					                _localctx.flagsList.add(((FlagsContext)_localctx).flag2.getText());
					            
					}
				}

				}
				}
				setState(73);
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
	public static class Object_baseContext extends ParserRuleContext {
		public ObjectBaseParseRecord objectBase;
		public NameContext name;
		public GraphicsContext graphics;
		public Break_chanceContext break_chance;
		public Max_stackContext max_stack;
		public FlagsContext flags;
		public NameContext name() {
			return getRuleContext(NameContext.class,0);
		}
		public List<GraphicsContext> graphics() {
			return getRuleContexts(GraphicsContext.class);
		}
		public GraphicsContext graphics(int i) {
			return getRuleContext(GraphicsContext.class,i);
		}
		public List<Break_chanceContext> break_chance() {
			return getRuleContexts(Break_chanceContext.class);
		}
		public Break_chanceContext break_chance(int i) {
			return getRuleContext(Break_chanceContext.class,i);
		}
		public List<Max_stackContext> max_stack() {
			return getRuleContexts(Max_stackContext.class);
		}
		public Max_stackContext max_stack(int i) {
			return getRuleContext(Max_stackContext.class,i);
		}
		public List<FlagsContext> flags() {
			return getRuleContexts(FlagsContext.class);
		}
		public FlagsContext flags(int i) {
			return getRuleContext(FlagsContext.class,i);
		}
		public Object_baseContext(ParserRuleContext parent, int invokingState) {
			super(parent, invokingState);
		}
		@Override public int getRuleIndex() { return RULE_object_base; }
		@Override
		public void enterRule(ParseTreeListener listener) {
			if ( listener instanceof ObjectBaseGrammarListener ) ((ObjectBaseGrammarListener)listener).enterObject_base(this);
		}
		@Override
		public void exitRule(ParseTreeListener listener) {
			if ( listener instanceof ObjectBaseGrammarListener ) ((ObjectBaseGrammarListener)listener).exitObject_base(this);
		}
		@Override
		public <T> T accept(ParseTreeVisitor<? extends T> visitor) {
			if ( visitor instanceof ObjectBaseGrammarVisitor ) return ((ObjectBaseGrammarVisitor<? extends T>)visitor).visitObject_base(this);
			else return visitor.visitChildren(this);
		}
	}

	public final Object_baseContext object_base() throws RecognitionException {
		Object_baseContext _localctx = new Object_baseContext(_ctx, getState());
		enterRule(_localctx, 12, RULE_object_base);

		            String name = "";
		            String tVal = "";
		            String colour = "";
		            List<String> flags = new ArrayList<>();
		            String breakChance = "";
		            String maxStack = "";
		            int line = 0;
		        
		int _la;
		try {
			enterOuterAlt(_localctx, 1);
			{
			setState(74);
			((Object_baseContext)_localctx).name = name();

			                line = ((Object_baseContext)_localctx).name.lineNo;
			                name = ((Object_baseContext)_localctx).name.nameStr;
			                tVal = ((Object_baseContext)_localctx).name.tValue;
			            
			setState(90);
			_errHandler.sync(this);
			_la = _input.LA(1);
			while ((((_la) & ~0x3f) == 0 && ((1L << _la) & 240L) != 0)) {
				{
				setState(88);
				_errHandler.sync(this);
				switch (_input.LA(1)) {
				case GRAPHICS:
					{
					setState(76);
					((Object_baseContext)_localctx).graphics = graphics();

					                colour = ((Object_baseContext)_localctx).graphics.colour;
					            
					}
					break;
				case BREAK:
					{
					setState(79);
					((Object_baseContext)_localctx).break_chance = break_chance();

					                breakChance = ((Object_baseContext)_localctx).break_chance.breakChance;
					            
					}
					break;
				case MAX_STACK:
					{
					setState(82);
					((Object_baseContext)_localctx).max_stack = max_stack();

					                maxStack = ((Object_baseContext)_localctx).max_stack.maxStack;
					            
					}
					break;
				case FLAGS:
					{
					setState(85);
					((Object_baseContext)_localctx).flags = flags();

					                flags.addAll(((Object_baseContext)_localctx).flags.flagsList);
					            
					}
					break;
				default:
					throw new NoViableAltException(this);
				}
				}
				setState(92);
				_errHandler.sync(this);
				_la = _input.LA(1);
			}
			}
			_ctx.stop = _input.LT(-1);

			            ((Object_baseContext)_localctx).objectBase =  new ObjectBaseParseRecord(
			                name, tVal, colour, flags, breakChance, maxStack, line);
			        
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
		public List<ObjectBaseParseRecord> objectBaseList;
		public Default_valueContext default_value;
		public Object_baseContext object_base;
		public TerminalNode EOF() { return getToken(ObjectBaseGrammar.EOF, 0); }
		public List<Default_valueContext> default_value() {
			return getRuleContexts(Default_valueContext.class);
		}
		public Default_valueContext default_value(int i) {
			return getRuleContext(Default_valueContext.class,i);
		}
		public List<Object_baseContext> object_base() {
			return getRuleContexts(Object_baseContext.class);
		}
		public Object_baseContext object_base(int i) {
			return getRuleContext(Object_baseContext.class,i);
		}
		public FileContext(ParserRuleContext parent, int invokingState) {
			super(parent, invokingState);
		}
		@Override public int getRuleIndex() { return RULE_file; }
		@Override
		public void enterRule(ParseTreeListener listener) {
			if ( listener instanceof ObjectBaseGrammarListener ) ((ObjectBaseGrammarListener)listener).enterFile(this);
		}
		@Override
		public void exitRule(ParseTreeListener listener) {
			if ( listener instanceof ObjectBaseGrammarListener ) ((ObjectBaseGrammarListener)listener).exitFile(this);
		}
		@Override
		public <T> T accept(ParseTreeVisitor<? extends T> visitor) {
			if ( visitor instanceof ObjectBaseGrammarVisitor ) return ((ObjectBaseGrammarVisitor<? extends T>)visitor).visitFile(this);
			else return visitor.visitChildren(this);
		}
	}

	public final FileContext file() throws RecognitionException {
		FileContext _localctx = new FileContext(_ctx, getState());
		enterRule(_localctx, 14, RULE_file);

		            ((FileContext)_localctx).objectBaseList =  new ArrayList<>();
		            String defaultMaxStack = "";
		            String defaultBreakChance = "";
		        
		int _la;
		try {
			enterOuterAlt(_localctx, 1);
			{
			setState(98);
			_errHandler.sync(this);
			_la = _input.LA(1);
			while (_la==DEFAULT_MAX_STACK || _la==DEFAULT_BREAK_CHANCE) {
				{
				{
				setState(93);
				((FileContext)_localctx).default_value = default_value();

				                if (((FileContext)_localctx).default_value.maxStackNum.isEmpty())
				                    defaultBreakChance = ((FileContext)_localctx).default_value.breakChanceNum;
				                else
				                    defaultMaxStack = ((FileContext)_localctx).default_value.maxStackNum;
				            
				}
				}
				setState(100);
				_errHandler.sync(this);
				_la = _input.LA(1);
			}
			setState(106);
			_errHandler.sync(this);
			_la = _input.LA(1);
			while (_la==NAME) {
				{
				{
				setState(101);
				((FileContext)_localctx).object_base = object_base();

				                ObjectBaseParseRecord base = ((FileContext)_localctx).object_base.objectBase;
				                ObjectBaseParseRecord newBase;

				                if (base.breakChance().isEmpty() || base.maxStack().isEmpty()) {
				                    newBase = new ObjectBaseParseRecord(base.name(), base.tVal(), base.colour(),
				                    base.flags(),
				                    base.breakChance().isEmpty() ? defaultBreakChance : base.breakChance(),
				                    base.maxStack().isEmpty()    ? defaultMaxStack    : base.maxStack(), 
				                    base.line());
				                } else {
				                    newBase = base;
				                }

				                // add it to the list
				                _localctx.objectBaseList.add(newBase);
				            
				}
				}
				setState(108);
				_errHandler.sync(this);
				_la = _input.LA(1);
			}
			setState(109);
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
		"\u0004\u0001\u0013p\u0002\u0000\u0007\u0000\u0002\u0001\u0007\u0001\u0002"+
		"\u0002\u0007\u0002\u0002\u0003\u0007\u0003\u0002\u0004\u0007\u0004\u0002"+
		"\u0005\u0007\u0005\u0002\u0006\u0007\u0006\u0002\u0007\u0007\u0007\u0001"+
		"\u0000\u0001\u0000\u0001\u0000\u0001\u0000\u0001\u0000\u0001\u0000\u0003"+
		"\u0000\u0017\b\u0000\u0001\u0001\u0001\u0001\u0001\u0001\u0001\u0001\u0001"+
		"\u0001\u0001\u0001\u0001\u0001\u0001\u0001\u0001\u0001\u0003\u0001\"\b"+
		"\u0001\u0001\u0001\u0003\u0001%\b\u0001\u0001\u0002\u0001\u0002\u0001"+
		"\u0002\u0001\u0002\u0001\u0003\u0001\u0003\u0001\u0003\u0001\u0003\u0001"+
		"\u0004\u0001\u0004\u0001\u0004\u0001\u0004\u0001\u0005\u0001\u0005\u0004"+
		"\u00055\b\u0005\u000b\u0005\f\u00056\u0001\u0005\u0001\u0005\u0003\u0005"+
		";\b\u0005\u0001\u0005\u0004\u0005>\b\u0005\u000b\u0005\f\u0005?\u0001"+
		"\u0005\u0001\u0005\u0003\u0005D\b\u0005\u0005\u0005F\b\u0005\n\u0005\f"+
		"\u0005I\t\u0005\u0001\u0006\u0001\u0006\u0001\u0006\u0001\u0006\u0001"+
		"\u0006\u0001\u0006\u0001\u0006\u0001\u0006\u0001\u0006\u0001\u0006\u0001"+
		"\u0006\u0001\u0006\u0001\u0006\u0001\u0006\u0005\u0006Y\b\u0006\n\u0006"+
		"\f\u0006\\\t\u0006\u0001\u0007\u0001\u0007\u0001\u0007\u0005\u0007a\b"+
		"\u0007\n\u0007\f\u0007d\t\u0007\u0001\u0007\u0001\u0007\u0001\u0007\u0005"+
		"\u0007i\b\u0007\n\u0007\f\u0007l\t\u0007\u0001\u0007\u0001\u0007\u0001"+
		"\u0007\u0000\u0000\b\u0000\u0002\u0004\u0006\b\n\f\u000e\u0000\u0000v"+
		"\u0000\u0016\u0001\u0000\u0000\u0000\u0002$\u0001\u0000\u0000\u0000\u0004"+
		"&\u0001\u0000\u0000\u0000\u0006*\u0001\u0000\u0000\u0000\b.\u0001\u0000"+
		"\u0000\u0000\n2\u0001\u0000\u0000\u0000\fJ\u0001\u0000\u0000\u0000\u000e"+
		"b\u0001\u0000\u0000\u0000\u0010\u0011\u0005\u0002\u0000\u0000\u0011\u0012"+
		"\u0005\b\u0000\u0000\u0012\u0017\u0006\u0000\uffff\uffff\u0000\u0013\u0014"+
		"\u0005\u0001\u0000\u0000\u0014\u0015\u0005\b\u0000\u0000\u0015\u0017\u0006"+
		"\u0000\uffff\uffff\u0000\u0016\u0010\u0001\u0000\u0000\u0000\u0016\u0013"+
		"\u0001\u0000\u0000\u0000\u0017\u0001\u0001\u0000\u0000\u0000\u0018\u0019"+
		"\u0005\u0003\u0000\u0000\u0019\u001a\u0005\f\u0000\u0000\u001a\u001b\u0005"+
		"\r\u0000\u0000\u001b\u001c\u0005\u000f\u0000\u0000\u001c\u001d\u0001\u0000"+
		"\u0000\u0000\u001d%\u0006\u0001\uffff\uffff\u0000\u001e\u001f\u0005\u0003"+
		"\u0000\u0000\u001f!\u0005\f\u0000\u0000 \"\u0005\u000e\u0000\u0000! \u0001"+
		"\u0000\u0000\u0000!\"\u0001\u0000\u0000\u0000\"#\u0001\u0000\u0000\u0000"+
		"#%\u0006\u0001\uffff\uffff\u0000$\u0018\u0001\u0000\u0000\u0000$\u001e"+
		"\u0001\u0000\u0000\u0000%\u0003\u0001\u0000\u0000\u0000&\'\u0005\u0004"+
		"\u0000\u0000\'(\u0005\u000f\u0000\u0000()\u0006\u0002\uffff\uffff\u0000"+
		")\u0005\u0001\u0000\u0000\u0000*+\u0005\u0005\u0000\u0000+,\u0005\b\u0000"+
		"\u0000,-\u0006\u0003\uffff\uffff\u0000-\u0007\u0001\u0000\u0000\u0000"+
		"./\u0005\u0006\u0000\u0000/0\u0005\b\u0000\u000001\u0006\u0004\uffff\uffff"+
		"\u00001\t\u0001\u0000\u0000\u00002:\u0005\u0007\u0000\u000035\u0005\u0012"+
		"\u0000\u000043\u0001\u0000\u0000\u000056\u0001\u0000\u0000\u000064\u0001"+
		"\u0000\u0000\u000067\u0001\u0000\u0000\u00007;\u0001\u0000\u0000\u0000"+
		"89\u0005\u0011\u0000\u00009;\u0006\u0005\uffff\uffff\u0000:4\u0001\u0000"+
		"\u0000\u0000:8\u0001\u0000\u0000\u0000:;\u0001\u0000\u0000\u0000;G\u0001"+
		"\u0000\u0000\u0000<>\u0005\u0012\u0000\u0000=<\u0001\u0000\u0000\u0000"+
		">?\u0001\u0000\u0000\u0000?=\u0001\u0000\u0000\u0000?@\u0001\u0000\u0000"+
		"\u0000@C\u0001\u0000\u0000\u0000AB\u0005\u0011\u0000\u0000BD\u0006\u0005"+
		"\uffff\uffff\u0000CA\u0001\u0000\u0000\u0000CD\u0001\u0000\u0000\u0000"+
		"DF\u0001\u0000\u0000\u0000E=\u0001\u0000\u0000\u0000FI\u0001\u0000\u0000"+
		"\u0000GE\u0001\u0000\u0000\u0000GH\u0001\u0000\u0000\u0000H\u000b\u0001"+
		"\u0000\u0000\u0000IG\u0001\u0000\u0000\u0000JK\u0003\u0002\u0001\u0000"+
		"KZ\u0006\u0006\uffff\uffff\u0000LM\u0003\u0004\u0002\u0000MN\u0006\u0006"+
		"\uffff\uffff\u0000NY\u0001\u0000\u0000\u0000OP\u0003\u0006\u0003\u0000"+
		"PQ\u0006\u0006\uffff\uffff\u0000QY\u0001\u0000\u0000\u0000RS\u0003\b\u0004"+
		"\u0000ST\u0006\u0006\uffff\uffff\u0000TY\u0001\u0000\u0000\u0000UV\u0003"+
		"\n\u0005\u0000VW\u0006\u0006\uffff\uffff\u0000WY\u0001\u0000\u0000\u0000"+
		"XL\u0001\u0000\u0000\u0000XO\u0001\u0000\u0000\u0000XR\u0001\u0000\u0000"+
		"\u0000XU\u0001\u0000\u0000\u0000Y\\\u0001\u0000\u0000\u0000ZX\u0001\u0000"+
		"\u0000\u0000Z[\u0001\u0000\u0000\u0000[\r\u0001\u0000\u0000\u0000\\Z\u0001"+
		"\u0000\u0000\u0000]^\u0003\u0000\u0000\u0000^_\u0006\u0007\uffff\uffff"+
		"\u0000_a\u0001\u0000\u0000\u0000`]\u0001\u0000\u0000\u0000ad\u0001\u0000"+
		"\u0000\u0000b`\u0001\u0000\u0000\u0000bc\u0001\u0000\u0000\u0000cj\u0001"+
		"\u0000\u0000\u0000db\u0001\u0000\u0000\u0000ef\u0003\f\u0006\u0000fg\u0006"+
		"\u0007\uffff\uffff\u0000gi\u0001\u0000\u0000\u0000he\u0001\u0000\u0000"+
		"\u0000il\u0001\u0000\u0000\u0000jh\u0001\u0000\u0000\u0000jk\u0001\u0000"+
		"\u0000\u0000km\u0001\u0000\u0000\u0000lj\u0001\u0000\u0000\u0000mn\u0005"+
		"\u0000\u0000\u0001n\u000f\u0001\u0000\u0000\u0000\f\u0016!$6:?CGXZbj";
	public static final ATN _ATN =
		new ATNDeserializer().deserialize(_serializedATN.toCharArray());
	static {
		_decisionToDFA = new DFA[_ATN.getNumberOfDecisions()];
		for (int i = 0; i < _ATN.getNumberOfDecisions(); i++) {
			_decisionToDFA[i] = new DFA(_ATN.getDecisionState(i), i);
		}
	}
}
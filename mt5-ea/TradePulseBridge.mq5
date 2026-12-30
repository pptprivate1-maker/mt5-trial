//+------------------------------------------------------------------+
//|                                            TradePulseBridge.mq5  |
//|     100% Free Multi-Account MT5 EA Bridge for TradePulse App     |
//|  - Zero MetaApi fee & Zero PyTrader license / symbol limits      |
//|  - Zero DLL imports needed (prop-firm safe native WebRequest)    |
//|  - Auto filling-mode detection + broker suffix resolver          |
//|  - Attach to 1 chart per MT5 terminal (PC or VPS).               |
//+------------------------------------------------------------------+
#property copyright "TradePulse"
#property version   "2.00"
#property strict

#include <Trade\Trade.mqh>

input string InpServerUrl      = "https://your-backend.onrender.com"; // Your Node.js backend URL (no trailing slash)
input string InpBridgeSecret   = "";                                    // Optional BACKEND_ACCESS_TOKEN
input string InpAccountTag     = "PropAccount-1";                       // Friendly name shown in app (e.g. FTMO-100K)
input int    InpPollMs         = 500;                                   // Sync interval in ms (300-2000)
input ulong  InpMagicNumber    = 202612;                                // EA Magic Number
input int    InpSlippagePoints = 30;                                    // Max deviation in points
input string InpWatchSymbols   = "EURUSD,GBPUSD,XAUUSD,USDJPY,US30,BTCUSD"; // Multi-symbol live quotes

CTrade trade;
string g_accountKey = "";
datetime g_lastCandleSync = 0;

//+------------------------------------------------------------------+
int OnInit()
{
   trade.SetExpertMagicNumber(InpMagicNumber);
   trade.SetDeviationInPoints(InpSlippagePoints);
   trade.SetAsyncMode(false);

   long login = AccountInfoInteger(ACCOUNT_LOGIN);
   string server = AccountInfoString(ACCOUNT_SERVER);
   g_accountKey = IntegerToString(login) + "@" + CleanJson(server);

   int ms = MathMax(250, MathMin(5000, InpPollMs));
   EventSetMillisecondTimer(ms);

   Print("TradePulseBridge v2.0 initialized for ", g_accountKey, " [", InpAccountTag, "] -> ", InpServerUrl);
   SendHeartbeat();
   PushCandles(_Symbol, PERIOD_M15, 100);
   return(INIT_SUCCEEDED);
}

//+------------------------------------------------------------------+
void OnDeinit(const int reason)
{
   EventKillTimer();
}

//+------------------------------------------------------------------+
void OnTimer()
{
   SendHeartbeat();
   if(TimeCurrent() - g_lastCandleSync >= 10)
   {
      PushCandles(_Symbol, PERIOD_M15, 100);
      g_lastCandleSync = TimeCurrent();
   }
}

//+------------------------------------------------------------------+
void SendHeartbeat()
{
   string url = TrimSlash(InpServerUrl) + "/ea/heartbeat";
   string payload = BuildHeartbeatJson();
   string response = "";
   int code = HttpPost(url, payload, response);
   if(code == 200 && StringLen(response) > 0)
   {
      ProcessCommands(response);
   }
}

//+------------------------------------------------------------------+
string BuildQuotesJson()
{
   string rawList[];
   int count = StringSplit(InpWatchSymbols, ',', rawList);
   string out = "{";
   int added = 0;

   // Always include current chart symbol
   double cBid = SymbolInfoDouble(_Symbol, SYMBOL_BID);
   double cAsk = SymbolInfoDouble(_Symbol, SYMBOL_ASK);
   if(cBid > 0 && cAsk > 0)
   {
      int d = (int)SymbolInfoInteger(_Symbol, SYMBOL_DIGITS);
      out += "\"" + CleanJson(StringToUpperCopy(_Symbol)) + "\":{\"bid\":" + DoubleToString(cBid, d) + ",\"ask\":" + DoubleToString(cAsk, d) + "}";
      added++;
   }

   for(int i = 0; i < count && added < 14; i++)
   {
      string wanted = TrimSpaces(rawList[i]);
      if(StringLen(wanted) == 0) continue;
      string resolved = ResolveBrokerSymbol(wanted);
      if(StringLen(resolved) == 0) continue;
      string upperWanted = StringToUpperCopy(wanted);
      if(upperWanted == StringToUpperCopy(_Symbol)) continue;

      SymbolSelect(resolved, true);
      double bid = SymbolInfoDouble(resolved, SYMBOL_BID);
      double ask = SymbolInfoDouble(resolved, SYMBOL_ASK);
      if(bid <= 0 || ask <= 0) continue;
      int digits = (int)SymbolInfoInteger(resolved, SYMBOL_DIGITS);
      if(added > 0) out += ",";
      out += "\"" + CleanJson(upperWanted) + "\":{\"bid\":" + DoubleToString(bid, digits) + ",\"ask\":" + DoubleToString(ask, digits) + "}";
      added++;
   }
   out += "}";
   return out;
}

//+------------------------------------------------------------------+
string BuildHeartbeatJson()
{
   long login = AccountInfoInteger(ACCOUNT_LOGIN);
   string server = AccountInfoString(ACCOUNT_SERVER);
   string currency = AccountInfoString(ACCOUNT_CURRENCY);
   double balance = AccountInfoDouble(ACCOUNT_BALANCE);
   double equity = AccountInfoDouble(ACCOUNT_EQUITY);
   double margin = AccountInfoDouble(ACCOUNT_MARGIN);
   double freeMargin = AccountInfoDouble(ACCOUNT_MARGIN_FREE);
   long leverage = AccountInfoInteger(ACCOUNT_LEVERAGE);
   string name = AccountInfoString(ACCOUNT_NAME);

   double bid = SymbolInfoDouble(_Symbol, SYMBOL_BID);
   double ask = SymbolInfoDouble(_Symbol, SYMBOL_ASK);
   int symDigits = (int)SymbolInfoInteger(_Symbol, SYMBOL_DIGITS);

   string posJson = "[";
   int total = PositionsTotal();
   int added = 0;
   for(int i = 0; i < total; i++)
   {
      ulong ticket = PositionGetTicket(i);
      if(ticket == 0) continue;
      if(!PositionSelectByTicket(ticket)) continue;

      string sym = PositionGetString(POSITION_SYMBOL);
      long ptype = PositionGetInteger(POSITION_TYPE);
      double vol = PositionGetDouble(POSITION_VOLUME);
      double openP = PositionGetDouble(POSITION_PRICE_OPEN);
      double curP = PositionGetDouble(POSITION_PRICE_CURRENT);
      double sl = PositionGetDouble(POSITION_SL);
      double tp = PositionGetDouble(POSITION_TP);
      double profit = PositionGetDouble(POSITION_PROFIT);
      double swap = PositionGetDouble(POSITION_SWAP);
      string comment = PositionGetString(POSITION_COMMENT);
      int pDigits = (int)SymbolInfoInteger(sym, SYMBOL_DIGITS);
      if(pDigits <= 0) pDigits = 5;

      if(added > 0) posJson += ",";
      posJson += "{";
      posJson += "\"id\":\"" + IntegerToString((long)ticket) + "\",";
      posJson += "\"symbol\":\"" + CleanJson(sym) + "\",";
      posJson += "\"type\":\"" + (ptype == POSITION_TYPE_SELL ? "POSITION_TYPE_SELL" : "POSITION_TYPE_BUY") + "\",";
      posJson += "\"volume\":" + DoubleToString(vol, 3) + ",";
      posJson += "\"openPrice\":" + DoubleToString(openP, pDigits) + ",";
      posJson += "\"currentPrice\":" + DoubleToString(curP, pDigits) + ",";
      posJson += "\"sl\":" + DoubleToString(sl, pDigits) + ",";
      posJson += "\"tp\":" + DoubleToString(tp, pDigits) + ",";
      posJson += "\"profit\":" + DoubleToString(profit, 2) + ",";
      posJson += "\"swap\":" + DoubleToString(swap, 2) + ",";
      posJson += "\"comment\":\"" + CleanJson(comment) + "\"";
      posJson += "}";
      added++;
   }
   posJson += "]";

   string json = "{";
   json += "\"accountKey\":\"" + CleanJson(g_accountKey) + "\",";
   json += "\"tag\":\"" + CleanJson(InpAccountTag) + "\",";
   json += "\"account\":{";
   json += "\"login\":\"" + IntegerToString(login) + "\",";
   json += "\"server\":\"" + CleanJson(server) + "\",";
   json += "\"currency\":\"" + CleanJson(currency) + "\",";
   json += "\"balance\":" + DoubleToString(balance, 2) + ",";
   json += "\"equity\":" + DoubleToString(equity, 2) + ",";
   json += "\"margin\":" + DoubleToString(margin, 2) + ",";
   json += "\"freeMargin\":" + DoubleToString(freeMargin, 2) + ",";
   json += "\"leverage\":" + IntegerToString(leverage) + ",";
   json += "\"name\":\"" + CleanJson(name) + "\"";
   json += "},";
   json += "\"quote\":{\"symbol\":\"" + CleanJson(StringToUpperCopy(_Symbol)) + "\",\"bid\":" + DoubleToString(bid, symDigits) + ",\"ask\":" + DoubleToString(ask, symDigits) + "},";
   json += "\"quotes\":" + BuildQuotesJson() + ",";
   json += "\"positions\":" + posJson;
   json += "}";
   return json;
}

//+------------------------------------------------------------------+
void ProcessCommands(string body)
{
   int arrStart = StringFind(body, "\"commands\":[");
   if(arrStart < 0) return;
   int pos = arrStart + 12;
   while(true)
   {
      int objStart = StringFind(body, "{", pos);
      if(objStart < 0) break;
      int objEnd = StringFind(body, "}", objStart);
      if(objEnd < 0) break;

      string cmdObj = StringSubstr(body, objStart, objEnd - objStart + 1);
      ExecuteSingleCommand(cmdObj);
      pos = objEnd + 1;
   }
}

//+------------------------------------------------------------------+
void ExecuteSingleCommand(string obj)
{
   string cmdId  = JsonStr(obj, "id");
   string action = JsonStr(obj, "action");
   if(StringLen(cmdId) == 0 || StringLen(action) == 0) return;

   if(action == "CANDLES")
   {
      string symReq = JsonStr(obj, "symbol");
      string tfStr = JsonStr(obj, "timeframe");
      string sym = ResolveBrokerSymbol(StringLen(symReq) > 0 ? symReq : _Symbol);
      if(StringLen(sym) == 0) sym = _Symbol;
      PushCandles(sym, ParseTimeframe(tfStr), 100);
      SendAck(cmdId, true, "OK", "Candles synced for " + sym);
      return;
   }

   if(action == "ORDER")
   {
      string symReq = JsonStr(obj, "symbol");
      string sym = ResolveBrokerSymbol(symReq);
      string side = JsonStr(obj, "side");
      double vol = JsonNum(obj, "volume");
      double sl = JsonNum(obj, "sl");
      double tp = JsonNum(obj, "tp");

      if(StringLen(sym) == 0 || !SymbolSelect(sym, true))
      {
         SendAck(cmdId, false, "ERR_SYMBOL", "Broker symbol not found: " + symReq);
         return;
      }

      // Critical prop-firm fix: auto-match broker filling mode (FOK / IOC / RETURN)
      trade.SetTypeFillingBySymbol(sym);

      int digits = (int)SymbolInfoInteger(sym, SYMBOL_DIGITS);
      double normSl = sl > 0 ? NormalizeDouble(sl, digits) : 0.0;
      double normTp = tp > 0 ? NormalizeDouble(tp, digits) : 0.0;
      double normVol = NormalizeVolume(sym, vol);

      bool ok = (side == "sell")
         ? trade.Sell(normVol, sym, 0.0, normSl, normTp, "TradePulse")
         : trade.Buy(normVol, sym, 0.0, normSl, normTp, "TradePulse");

      uint ret = trade.ResultRetcode();
      string desc = trade.ResultRetcodeDescription();
      bool filled = ok && (ret == TRADE_RETCODE_DONE || ret == TRADE_RETCODE_PLACED || ret == TRADE_RETCODE_DONE_PARTIAL);
      SendAck(cmdId, filled, filled ? "TRADE_RETCODE_DONE" : "RETCODE_" + IntegerToString((int)ret), sym + " " + side + " " + DoubleToString(normVol, 2) + ": " + desc);
      return;
   }

   if(action == "MODIFY")
   {
      ulong ticket = (ulong)StringToInteger(JsonStr(obj, "positionId"));
      double sl = JsonNum(obj, "sl");
      double tp = JsonNum(obj, "tp");
      if(!PositionSelectByTicket(ticket))
      {
         SendAck(cmdId, false, "NOT_FOUND", "Position not found: " + IntegerToString((long)ticket));
         return;
      }
      string sym = PositionGetString(POSITION_SYMBOL);
      int digits = (int)SymbolInfoInteger(sym, SYMBOL_DIGITS);
      double curSl = PositionGetDouble(POSITION_SL);
      double curTp = PositionGetDouble(POSITION_TP);
      double finalSl = sl > 0 ? NormalizeDouble(sl, digits) : curSl;
      double finalTp = tp > 0 ? NormalizeDouble(tp, digits) : curTp;

      bool ok = trade.PositionModify(ticket, finalSl, finalTp);
      uint ret = trade.ResultRetcode();
      SendAck(cmdId, ok && ret == TRADE_RETCODE_DONE, "RETCODE_" + IntegerToString((int)ret), trade.ResultRetcodeDescription());
      return;
   }

   if(action == "CLOSE")
   {
      ulong ticket = (ulong)StringToInteger(JsonStr(obj, "positionId"));
      if(PositionSelectByTicket(ticket))
      {
         trade.SetTypeFillingBySymbol(PositionGetString(POSITION_SYMBOL));
      }
      bool ok = trade.PositionClose(ticket);
      uint ret = trade.ResultRetcode();
      SendAck(cmdId, ok && ret == TRADE_RETCODE_DONE, "RETCODE_" + IntegerToString((int)ret), trade.ResultRetcodeDescription());
      return;
   }
}

//+------------------------------------------------------------------+
// Resolves broker-specific suffixes like EURUSD.m, EURUSD.pro, XAUUSD.c
string ResolveBrokerSymbol(string wanted)
{
   string w = TrimSpaces(wanted);
   if(StringLen(w) == 0) return "";
   if(SymbolSelect(w, true)) return w;

   string upperW = StringToUpperCopy(w);
   // Search Market Watch first
   int totalMW = SymbolsTotal(true);
   for(int i = 0; i < totalMW; i++)
   {
      string s = SymbolName(i, true);
      if(StringFind(StringToUpperCopy(s), upperW) == 0) return s;
   }
   // Search full broker symbol catalog
   int totalAll = SymbolsTotal(false);
   for(int i = 0; i < totalAll; i++)
   {
      string s = SymbolName(i, false);
      if(StringFind(StringToUpperCopy(s), upperW) == 0)
      {
         SymbolSelect(s, true);
         return s;
      }
   }
   return "";
}

//+------------------------------------------------------------------+
void PushCandles(string sym, ENUM_TIMEFRAMES tf, int count)
{
   string resolved = ResolveBrokerSymbol(sym);
   if(StringLen(resolved) == 0 || !SymbolSelect(resolved, true)) return;
   MqlRates rates[];
   ArraySetAsSeries(rates, false);
   int copied = CopyRates(resolved, tf, 0, count, rates);
   if(copied <= 0) return;

   int digits = (int)SymbolInfoInteger(resolved, SYMBOL_DIGITS);
   string arr = "[";
   for(int i = 0; i < copied; i++)
   {
      if(i > 0) arr += ",";
      arr += "{";
      arr += "\"timeMs\":" + IntegerToString((long)rates[i].time * 1000) + ",";
      arr += "\"open\":" + DoubleToString(rates[i].open, digits) + ",";
      arr += "\"high\":" + DoubleToString(rates[i].high, digits) + ",";
      arr += "\"low\":" + DoubleToString(rates[i].low, digits) + ",";
      arr += "\"close\":" + DoubleToString(rates[i].close, digits) + ",";
      arr += "\"volume\":" + IntegerToString((long)rates[i].tick_volume);
      arr += "}";
   }
   arr += "]";

   string payload = "{\"accountKey\":\"" + CleanJson(g_accountKey) + "\",\"symbol\":\"" + CleanJson(StringToUpperCopy(sym)) + "\",\"timeframe\":\"" + TfToStr(tf) + "\",\"candles\":" + arr + "}";
   string resp = "";
   HttpPost(TrimSlash(InpServerUrl) + "/ea/candles", payload, resp);
}

//+------------------------------------------------------------------+
void SendAck(string cmdId, bool ok, string code, string message)
{
   string payload = "{\"accountKey\":\"" + CleanJson(g_accountKey) + "\",\"id\":\"" + CleanJson(cmdId) + "\",\"ok\":" + (ok ? "true" : "false") + ",\"code\":\"" + CleanJson(code) + "\",\"message\":\"" + CleanJson(message) + "\"}";
   string resp = "";
   HttpPost(TrimSlash(InpServerUrl) + "/ea/ack", payload, resp);
}

//+------------------------------------------------------------------+
int HttpPost(string url, string jsonBody, string &responseOut)
{
   char data[];
   char result[];
   string headers = "Content-Type: application/json\r\n";
   if(StringLen(InpBridgeSecret) > 0)
   {
      headers += "Authorization: Bearer " + InpBridgeSecret + "\r\n";
   }
   string resultHeaders = "";
   int len = StringToCharArray(jsonBody, data, 0, WHOLE_ARRAY, CP_UTF8);
   if(len > 0) ArrayResize(data, len - 1); // strip null terminator

   ResetLastError();
   int status = WebRequest("POST", url, headers, 3000, data, result, resultHeaders);
   if(status == -1)
   {
      int err = GetLastError();
      if(err == 4060 || err == 4014)
      {
         Print("Allow WebRequest URL in MT5: Tools -> Options -> Expert Advisors -> ", InpServerUrl);
      }
      return -1;
   }
   responseOut = CharArrayToString(result, 0, WHOLE_ARRAY, CP_UTF8);
   return status;
}

//+------------------------------------------------------------------+
double NormalizeVolume(string sym, double vol)
{
   double minV = SymbolInfoDouble(sym, SYMBOL_VOLUME_MIN);
   double maxV = SymbolInfoDouble(sym, SYMBOL_VOLUME_MAX);
   double step = SymbolInfoDouble(sym, SYMBOL_VOLUME_STEP);
   if(step <= 0) step = 0.01;
   if(minV <= 0) minV = step;
   if(maxV <= 0) maxV = 100.0;
   double clamped = MathMax(minV, MathMin(maxV, vol));
   int vDigits = 2;
   if(step < 0.01) vDigits = 3;
   else if(step >= 1.0) vDigits = 0;
   else if(step >= 0.1) vDigits = 1;
   return NormalizeDouble(MathRound(clamped / step) * step, vDigits);
}

ENUM_TIMEFRAMES ParseTimeframe(string tf)
{
   if(tf == "1m")  return PERIOD_M1;
   if(tf == "5m")  return PERIOD_M5;
   if(tf == "15m") return PERIOD_M15;
   if(tf == "1h")  return PERIOD_H1;
   if(tf == "4h")  return PERIOD_H4;
   if(tf == "1d")  return PERIOD_D1;
   return PERIOD_M15;
}

string TfToStr(ENUM_TIMEFRAMES tf)
{
   if(tf == PERIOD_M1)  return "1m";
   if(tf == PERIOD_M5)  return "5m";
   if(tf == PERIOD_M15) return "15m";
   if(tf == PERIOD_H1)  return "1h";
   if(tf == PERIOD_H4)  return "4h";
   if(tf == PERIOD_D1)  return "1d";
   return "15m";
}

string TrimSlash(string s)
{
   int n = StringLen(s);
   if(n > 0 && StringGetCharacter(s, n - 1) == '/') return StringSubstr(s, 0, n - 1);
   return s;
}

string TrimSpaces(string s)
{
   StringTrimLeft(s);
   StringTrimRight(s);
   return s;
}

string StringToUpperCopy(string s)
{
   string copy = s;
   StringToUpper(copy);
   return copy;
}

string CleanJson(string s)
{
   StringReplace(s, "\\", "\\\\");
   StringReplace(s, "\"", "\\\"");
   return s;
}

string JsonStr(string obj, string key)
{
   string pattern = "\"" + key + "\":";
   int start = StringFind(obj, pattern);
   if(start < 0) return "";
   start += StringLen(pattern);
   int len = StringLen(obj);
   while(start < len && StringGetCharacter(obj, start) == ' ') start++;
   if(start >= len || StringGetCharacter(obj, start) != '"') return "";
   start++;
   int end = StringFind(obj, "\"", start);
   if(end < 0) return "";
   return StringSubstr(obj, start, end - start);
}

double JsonNum(string obj, string key)
{
   string pattern = "\"" + key + "\":";
   int start = StringFind(obj, pattern);
   if(start < 0) return 0.0;
   start += StringLen(pattern);
   int len = StringLen(obj);
   while(start < len && StringGetCharacter(obj, start) == ' ') start++;
   int end = start;
   while(end < len)
   {
      ushort ch = StringGetCharacter(obj, end);
      if((ch >= '0' && ch <= '9') || ch == '.' || ch == '-') end++;
      else break;
   }
   if(end <= start) return 0.0;
   return StringToDouble(StringSubstr(obj, start, end - start));
}
//+------------------------------------------------------------------+

package chess.board;

import java.util.Arrays;

public class Position
{
    public static final String STARTING_FEN =
            "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";

    public static final int WHITE_KINGSIDE = 1;
    public static final int WHITE_QUEENSIDE = 2;
    public static final int BLACK_KINGSIDE = 4;
    public static final int BLACK_QUEENSIDE = 8;

    public static final int NO_SQUARE = -1;

    private long[] m_BitBoards;

    private long m_WhiteOccupancy;
    private long m_BlackOccupancy;
    private int m_SideToMove;
    private int m_CastlingRights;
    private int m_EnPassantSquare;
    private int m_HalfmoveClock;
    private int m_FullmoveNumber;
    private long m_PositionKey;
    private long[] m_PositionHistory;
    private int m_HistorySize;

    public Position()
    {
        SetStartingPosition();
    }

    /** Copies the board, counters, and known history without sharing mutable state. */
    public Position(Position other)
    {
        m_BitBoards = other.m_BitBoards.clone();
        m_WhiteOccupancy = other.m_WhiteOccupancy;
        m_BlackOccupancy = other.m_BlackOccupancy;
        m_SideToMove = other.m_SideToMove;
        m_CastlingRights = other.m_CastlingRights;
        m_EnPassantSquare = other.m_EnPassantSquare;
        m_HalfmoveClock = other.m_HalfmoveClock;
        m_FullmoveNumber = other.m_FullmoveNumber;
        m_PositionKey = other.m_PositionKey;
        m_PositionHistory = other.m_PositionHistory.clone();
        m_HistorySize = other.m_HistorySize;
    }

    /** A search pass expires en passant and starts a separate repetition history. */
    public Position AfterNullMove()
    {
        Position next = new Position(this);
        next.m_PositionKey ^= Zobrist.StateKey(next);
        next.m_SideToMove ^= 1;
        next.m_EnPassantSquare = NO_SQUARE;
        next.m_PositionKey ^= Zobrist.StateKey(next);
        next.m_PositionHistory[0] = next.m_PositionKey;
        next.m_HistorySize = 1;
        return next;
    }

    public void SetStartingPosition()
    {
        SetPosition(STARTING_FEN);
    }

    public static final class UndoState
    {
        private int move, piece, placedPiece, captured, capturedSquare;
        private int castlingRights, enPassantSquare, halfmoveClock, fullmoveNumber;
        private long positionKey;
    }

    public void MakeMove(int move, UndoState undo)
    {
        int from = Move.GetFrom(move);
        int to = Move.GetTo(move);
        int type = Move.GetType(move);
        int piece = GetPiece(from);
        int capturedSquare = type == Move.EN_PASSANT
                ? to + (m_SideToMove == Piece.WHITE ? -8 : 8) : to;
        int captured = GetPiece(capturedSquare);

        boolean pawn = (piece == Piece.WHITE_PAWN || piece == Piece.BLACK_PAWN);

        // Figures out what piece needs to be placed
        int placedPiece = type >= Move.PROMOTE_KNIGHT
                ? m_SideToMove * 6 + Piece.WHITE_KNIGHT + type - Move.PROMOTE_KNIGHT : piece;

        int halfmoveClock = pawn || captured != Piece.NONE ? 0 : m_HalfmoveClock + 1;
        int fullmoveNumber = m_SideToMove == Piece.BLACK
                ? m_FullmoveNumber + 1 : m_FullmoveNumber;

        undo.move = move;
        undo.piece = piece;
        undo.placedPiece = placedPiece;
        undo.captured = captured;
        undo.capturedSquare = capturedSquare;
        undo.castlingRights = m_CastlingRights;
        undo.enPassantSquare = m_EnPassantSquare;
        undo.halfmoveClock = m_HalfmoveClock;
        undo.fullmoveNumber = m_FullmoveNumber;
        undo.positionKey = m_PositionKey;

        m_PositionKey ^= Zobrist.StateKey(this);

        if (captured != Piece.NONE)
            TogglePiece(captured, 1L << capturedSquare);

        TogglePiece(piece, 1L << from);
        TogglePiece(placedPiece, 1L << to);
        if (type == Move.CASTLING)
            ToggleCastlingRook(piece, from, to);
        m_CastlingRights &= ~(CastlingRightsAt(from) | CastlingRightsAt(to));
        m_EnPassantSquare = pawn && Math.abs(to - from) == 16 ? (from + to) / 2 : NO_SQUARE;
        m_HalfmoveClock = halfmoveClock;
        m_FullmoveNumber = fullmoveNumber;
        m_SideToMove ^= 1;
        m_PositionKey ^= Zobrist.StateKey(this);
        if (m_HistorySize == m_PositionHistory.length)
            m_PositionHistory = Arrays.copyOf(m_PositionHistory, m_HistorySize * 2);
        m_PositionHistory[m_HistorySize++] = m_PositionKey;
    }

    public void UnmakeMove(UndoState undo)
    {
        int from = Move.GetFrom(undo.move);
        int to = Move.GetTo(undo.move);
        TogglePiece(undo.placedPiece, 1L << to);
        TogglePiece(undo.piece, 1L << from);
        if (undo.captured != Piece.NONE)
            TogglePiece(undo.captured, 1L << undo.capturedSquare);
        if (Move.GetType(undo.move) == Move.CASTLING)
            ToggleCastlingRook(undo.piece, from, to);
        m_CastlingRights = undo.castlingRights;
        m_EnPassantSquare = undo.enPassantSquare;
        m_HalfmoveClock = undo.halfmoveClock;
        m_FullmoveNumber = undo.fullmoveNumber;
        m_SideToMove ^= 1;
        m_PositionKey = undo.positionKey;
        m_HistorySize--;
    }

    private void ToggleCastlingRook(int king, int from, int to)
    {
        int rookFrom = to > from ? from + 3 : from - 4;
        int rookTo = to > from ? from + 1 : from - 1;
        int rook = king == Piece.WHITE_KING ? Piece.WHITE_ROOK : Piece.BLACK_ROOK;
        TogglePiece(rook, (1L << rookFrom) | (1L << rookTo));
    }

    private void TogglePiece(int piece, long squares)
    {
        m_PositionKey ^= Zobrist.PieceKey(piece, squares);
        m_BitBoards[piece] ^= squares;
        if (piece < Piece.BLACK_PAWN)
            m_WhiteOccupancy ^= squares;
        else
            m_BlackOccupancy ^= squares;
    }

    private static int CastlingRightsAt(int square)
    {
        return switch (square)
        {
            case 0 -> WHITE_QUEENSIDE;
            case 4 -> WHITE_KINGSIDE | WHITE_QUEENSIDE;
            case 7 -> WHITE_KINGSIDE;
            case 56 -> BLACK_QUEENSIDE;
            case 60 -> BLACK_KINGSIDE | BLACK_QUEENSIDE;
            case 63 -> BLACK_KINGSIDE;
            default -> 0;
        };
    }

    public String ToFen()
    {
        StringBuilder fen = new StringBuilder();

        // Add pieces to fen
        for (int rank = 7; rank >= 0; rank--)
        {
            int emptySquares = 0;
            for (int file = 0; file < 8; file++)
            {
                int piece = GetPiece(rank * 8 + file);
                if (piece == Piece.NONE)
                {
                    emptySquares++;
                    continue;
                }
                if (emptySquares > 0)
                {
                    fen.append(emptySquares);
                    emptySquares = 0;
                }
                fen.append(Piece.ToFenChar(piece));

            }
            if (emptySquares > 0)
                fen.append(emptySquares);
            if (rank > 0)
                fen.append('/');
        }

        fen.append(' ');

        fen.append(m_SideToMove == Piece.WHITE ? "w" : "b");

        fen.append(' ');

        if (m_CastlingRights == 0)
            fen.append('-');
        else
        {
            if ((m_CastlingRights & WHITE_KINGSIDE) != 0)
                fen.append('K');
            if ((m_CastlingRights & WHITE_QUEENSIDE) != 0)
                fen.append('Q');
            if ((m_CastlingRights & BLACK_KINGSIDE) != 0)
                fen.append('k');
            if ((m_CastlingRights & BLACK_QUEENSIDE) != 0)
                fen.append('q');
        }

        fen.append(' ');

        if (m_EnPassantSquare == NO_SQUARE)
            fen.append('-');
        else
        {
            fen.append((char)('a' + m_EnPassantSquare % 8));
            fen.append((char)('1' + m_EnPassantSquare / 8));
        }

        fen.append(' ');

        fen.append(m_HalfmoveClock);

        fen.append(' ');

        fen.append(m_FullmoveNumber);

        return fen.toString();
    }

    public void SetPosition(String fen)
    {
        if (fen == null || fen.isBlank())
        {
            throw new IllegalArgumentException("FEN cannot be empty");
        }
        String[] fenParts = fen.trim().split("\\s+");
        if (fenParts.length != 6)
        {
            throw new IllegalArgumentException("FEN must have 6 elements");
        }

        long[] bitBoards = ParsePlacement(fenParts[0]);

        int sideToMove;

        switch (fenParts[1])
        {
            case "w":
            {
                sideToMove = Piece.WHITE;
                break;
            }
            case "b":
            {
                sideToMove = Piece.BLACK;
                break;
            }
            default:
            {
                throw new IllegalArgumentException("Invalid FEN side to move");
            }
        }

        int castlingRights = ParseCastlingRights(fenParts[2]);
        int enPassantSquare = ParseEnPassantSquare(fenParts[3], sideToMove);
        int halfmoveClock = ParseCounter(fenParts[4]);
        int fullmoveNumber = ParseCounter(fenParts[5]);

        long whiteOccupancy = 0;
        long blackOccupancy = 0;

        for (int piece = Piece.WHITE_PAWN; piece <= Piece.WHITE_KING; piece++)
        {
            whiteOccupancy |= bitBoards[piece];
        }
        for (int piece = Piece.BLACK_PAWN; piece <= Piece.BLACK_KING; piece++)
        {
            blackOccupancy |= bitBoards[piece];
        }

        m_BitBoards = bitBoards;
        m_WhiteOccupancy = whiteOccupancy;
        m_BlackOccupancy = blackOccupancy;
        m_SideToMove = sideToMove;
        m_CastlingRights = castlingRights;
        m_EnPassantSquare = enPassantSquare;
        m_HalfmoveClock = halfmoveClock;
        m_FullmoveNumber = fullmoveNumber;
        m_PositionKey = Zobrist.ComputeKey(this);
        // A FEN describes only this position, even when its halfmove clock is nonzero.
        m_PositionHistory = new long[128];
        m_PositionHistory[0] = m_PositionKey;
        m_HistorySize = 1;
    }

    public int GetPiece(int square)
    {
        long mask = 1L << square;

        for (int piece = 0; piece < Piece.COUNT; piece++)
        {
            if ((m_BitBoards[piece] & mask) != 0)
            {
                return piece;
            }
        }
        return Piece.NONE;
    }

    public long GetBitBoard(int piece)
    {
        if (piece < 0 || Piece.COUNT <= piece)
        {
            throw new IllegalArgumentException("Invalid piece index: " + piece);
        }
        return m_BitBoards[piece];
    }

    public long GetOccupancy(int color)
    {
        return switch (color)
        {
            case Piece.WHITE -> m_WhiteOccupancy;
            case Piece.BLACK -> m_BlackOccupancy;
            default -> throw new IllegalArgumentException("Invalid color: " + color);
        };
    }

    public long GetOccupancy()
    {
        return m_WhiteOccupancy | m_BlackOccupancy;
    }

    public int GetSideToMove()
    {
        return m_SideToMove;
    }

    public int GetCastlingRights()
    {
        return m_CastlingRights;
    }

    public int GetEnPassantSquare()
    {
        return m_EnPassantSquare;
    }

    public int GetHalfmoveClock()
    {
        return m_HalfmoveClock;
    }

    public int GetFullmoveNumber()
    {
        return m_FullmoveNumber;
    }

    /**
     * Repetition identity; excludes move counters and unusable en-passant targets.
     * Draw adjudication also needs the halfmove clock and position history.
     */
    public long GetPositionKey()
    {
        return m_PositionKey;
    }

    /** Returns a copy of known position keys, from the last loaded FEN through the current position. */
    public long[] GetPositionHistory()
    {
        return Arrays.copyOf(m_PositionHistory, m_HistorySize);
    }

    /** Immutable snapshot of the halfmove clock and known history relevant to future draws. */
    public static final class DrawContext
    {
        private final int m_HalfmoveClock;
        private final long[] m_RepetitionHistory;

        private DrawContext(Position position)
        {
            m_HalfmoveClock = position.m_HalfmoveClock;
            m_RepetitionHistory = Arrays.copyOfRange(position.m_PositionHistory,
                    position.RepetitionHistoryStart(), position.m_HistorySize);
        }
    }

    public DrawContext CaptureDrawContext()
    {
        return new DrawContext(this);
    }

    /** Compares both sides' known repetition keys without copying history at lookup. */
    public boolean MatchesDrawContext(DrawContext context)
    {
        return m_HalfmoveClock == context.m_HalfmoveClock
                && Arrays.equals(m_PositionHistory, RepetitionHistoryStart(), m_HistorySize,
                        context.m_RepetitionHistory, 0, context.m_RepetitionHistory.length);
    }

    public DrawReason GetDrawReason()
    {
        // Prefer a board-only reason when it suffices, regardless of the history.
        if (HasInsufficientMaterial())
            return DrawReason.INSUFFICIENT_MATERIAL;
        if (m_HalfmoveClock >= 100)
            return DrawReason.FIFTY_MOVE_RULE;
        if (IsThreefoldRepetition())
            return DrawReason.THREEFOLD_REPETITION;
        return DrawReason.NONE;
    }

    private boolean IsThreefoldRepetition()
    {
        int occurrences = 1; // Include the current position.
        int current = m_HistorySize - 1;
        int first = RepetitionHistoryStart();
        // Only the same side to move can repeat; pawn moves and captures end the scan.
        for (int index = current - 2; index >= first; index -= 2)
        {
            if (m_PositionHistory[index] == m_PositionKey && ++occurrences == 3)
                return true;
        }
        return false;
    }

    private int RepetitionHistoryStart()
    {
        return Math.max(0, m_HistorySize - 1 - m_HalfmoveClock);
    }

    private boolean HasInsufficientMaterial()
    {
        long pawnsRooksQueens = m_BitBoards[Piece.WHITE_PAWN] | m_BitBoards[Piece.BLACK_PAWN]
                | m_BitBoards[Piece.WHITE_ROOK] | m_BitBoards[Piece.BLACK_ROOK]
                | m_BitBoards[Piece.WHITE_QUEEN] | m_BitBoards[Piece.BLACK_QUEEN];
        if (pawnsRooksQueens != 0)
            return false;

        long knights = m_BitBoards[Piece.WHITE_KNIGHT] | m_BitBoards[Piece.BLACK_KNIGHT];
        long bishops = m_BitBoards[Piece.WHITE_BISHOP] | m_BitBoards[Piece.BLACK_BISHOP];
        if (Long.bitCount(knights | bishops) <= 1)
            return true;
        if (knights != 0)
            return false;

        // With only kings and bishops, all bishops must occupy the same square color.
        long darkSquares = 0xAA55AA55AA55AA55L;
        return (bishops & darkSquares) == 0 || (bishops & ~darkSquares) == 0;
    }

    private long[] ParsePlacement(String placement)
    {
        long[] bitBoards = new long[Piece.COUNT];
        String[] ranks = placement.split("/", -1);
        if (ranks.length != 8)
        {
            throw new IllegalArgumentException("FEN must have 8 ranks");
        }

        for (int rank = 7; rank >= 0; rank--)
        {
            int file = 0;

            for (char symbol : ranks[7 - rank].toCharArray()) {
                if ('1' <= symbol && symbol <= '8') {
                    file += symbol - '0';
                } else {
                    int piece = Piece.FromFenChar(symbol);
                    bitBoards[piece] |= 1L << ((rank * 8) + file);

                    file++;
                }
            }
        }

        return bitBoards;
    }

    private int ParseCastlingRights(String castlingRights)
    {
        if (castlingRights.equals("-"))
        {
            return 0;
        }
        int rights = 0;

        for (char symbol : castlingRights.toCharArray())
        {
            switch (symbol)
            {
                case 'K':
                {
                    rights |= WHITE_KINGSIDE;
                    break;
                }
                case 'Q':
                {
                    rights |= WHITE_QUEENSIDE;
                    break;
                }
                case 'k':
                {
                    rights |= BLACK_KINGSIDE;
                    break;
                }
                case 'q':
                {
                    rights |= BLACK_QUEENSIDE;
                    break;
                }
            }

        }

        return rights;
    }

    private int ParseEnPassantSquare(String square, int sideToMove)
    {
        if (square.equals("-"))
        {
            return NO_SQUARE;
        }

        return (square.charAt(1) - '1') * 8 + square.charAt(0) - 'a';
    }

    private int ParseCounter(String counter)
    {
        for (char symbol : counter.toCharArray())
        {
            if (symbol < '0' || symbol > '9')
            {
                throw new IllegalArgumentException("Can only parse counter from numbers");
            }
        }
        int value;
        try
        {
            value = Integer.parseInt(counter);
        }
        catch (NumberFormatException exception)
        {
            throw new IllegalArgumentException("FEN surpasses integer range", exception);
        }
        return value;
    }



}

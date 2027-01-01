package chess.eval;

import chess.board.Piece;
import chess.board.Position;

public class Evaluator
{
    private static final int[] PIECE_VALUES = {100, 300, 320, 500, 900, 0};
    // Remaining knights/bishops count 1, rooks 2, queens 4; pawns/kings count 0.
    // Both starting armies total 24. Promotions may exceed that, so clamp the phase.
    private static final int[] PHASE_WEIGHTS = {0, 1, 1, 2, 4, 0};
    private static final int MAX_PHASE = 24;
    private static final long FILE_A = 0x0101010101010101L;
    private static final long FILE_H = FILE_A << 7;

    private record PawnPenalty(int middlegame, int endgame)
    {
    }

    private static long Adjacent(long squares)
    {
        return ((squares & ~FILE_A) >>> 1) | ((squares & ~FILE_H) << 1);
    }

    // Both sides are evaluated with friendly pawns moving toward rank eight.
    private static PawnPenalty EvaluatePawns(long pawns, long enemy)
    {
        long forward = pawns;
        forward |= forward << 8;
        forward |= forward << 16;
        forward |= forward << 32;
        long files = forward;
        files |= files >>> 8;
        files |= files >>> 16;
        files |= files >>> 32;

        long neighbors = Adjacent(files);
        int doubled = Long.bitCount(pawns & (forward << 8));
        int isolated = Long.bitCount(pawns & ~neighbors);
        // All neighbors are ahead and an enemy pawn controls the next square.
        long unsupported = pawns & neighbors & ~Adjacent(forward);
        long advances = (unsupported << 8) & ~(pawns | enemy);
        int backward = Long.bitCount(advances & (Adjacent(enemy) >>> 8));
        return new PawnPenalty(10 * doubled + 12 * isolated + 8 * backward,
                16 * doubled + 14 * isolated + 10 * backward);
    }

    /** Static centipawn score; draw adjudication belongs to search. Does not mutate position. */
    public int Evaluate(Position position)
    {
        int middlegame = 0;
        int endgame = 0;
        int phase = 0;
        for (int piece = 0; piece < Piece.COUNT; piece++)
        {
            int type = piece % 6;
            int sign = piece < Piece.BLACK_PAWN ? 1 : -1;
            long squares = position.GetBitBoard(piece);
            phase += Long.bitCount(squares) * PHASE_WEIGHTS[type];
            while (squares != 0)
            {
                int square = Long.numberOfTrailingZeros(squares);
                middlegame += sign * (PIECE_VALUES[type] + PieceSquareTables.GetMiddlegame(piece, square));
                endgame += sign * (PIECE_VALUES[type] + PieceSquareTables.GetEndgame(piece, square));
                squares &= squares - 1;
            }
        }
        long white = position.GetBitBoard(Piece.WHITE_PAWN);
        long black = position.GetBitBoard(Piece.BLACK_PAWN);
        PawnPenalty whitePenalty = EvaluatePawns(white, black);
        PawnPenalty blackPenalty = EvaluatePawns(Long.reverseBytes(black), Long.reverseBytes(white));
        middlegame += blackPenalty.middlegame() - whitePenalty.middlegame();
        endgame += blackPenalty.endgame() - whitePenalty.endgame();
        phase = Math.min(MAX_PHASE, phase);
        // Divide once after summing both colors; Java truncates toward zero symmetrically.
        int score = (middlegame * phase + endgame * (MAX_PHASE - phase)) / MAX_PHASE;
        return position.GetSideToMove() == Piece.WHITE ? score : -score;
    }
}

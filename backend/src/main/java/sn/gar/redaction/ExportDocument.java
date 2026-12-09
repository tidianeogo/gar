package sn.gar.redaction;

import com.lowagie.text.Chunk;
import com.lowagie.text.Document;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.apache.poi.xwpf.usermodel.*;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.springframework.stereotype.Component;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Génération du document (R-DOC-011) en PDF (OpenPDF) et en Word (Apache POI) selon le plan du gabarit : page de
 * garde, sections dans l'ordre, texte rédigé, tableaux référencés (figés si le document est validé) avec leur source
 * et leur date de lecture. Le recueil enchaîne la présentation générale et les PAP dans l'ordre des programmes.
 */
@Component
public class ExportDocument {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final Color ORANGE = new Color(0xff, 0x60, 0x11), GRIS = new Color(0x5d, 0x5f, 0x62), FOND = new Color(0xf2, 0xf2, 0xf2);

    /** Bloc de texte extrait du HTML rédigé : titre, paragraphe ou puce. */
    private record Bloc(String type, String texte) {}

    private static List<Bloc> blocs(String html) {
        List<Bloc> l = new ArrayList<>();
        if (html == null || html.isBlank()) return l;
        for (Element e : Jsoup.parseBodyFragment(html).body().children()) {
            switch (e.tagName()) {
                case "h1", "h2", "h3", "h4" -> l.add(new Bloc("titre", e.text()));
                case "ul", "ol" -> e.select("li").forEach(li -> l.add(new Bloc("puce", li.text())));
                default -> { if (!e.text().isBlank()) l.add(new Bloc("p", e.text())); }
            }
        }
        if (l.isEmpty()) l.add(new Bloc("p", Jsoup.parse(html).text()));
        return l;
    }

    private static String statut(RedactionService.DocumentVue d) {
        return switch (d.statut()) {
            case "VALIDE" -> "Validé le " + (d.valideLe() == null ? "" : d.valideLe().format(DATE));
            case "TRANSMIS" -> "Transmis le " + (d.transmisLe() == null ? "" : d.transmisLe().format(DATE));
            case "VERROUILLE" -> "Version LFI verrouillée";
            case "SOUMIS" -> "Soumis — projet";
            default -> "Brouillon — projet de travail";
        };
    }

    private static String source(RedactionService.TableauVue t) {
        CatalogueTableaux.Tableau x = t.donnees();
        String quand = t.fige() && t.figeLe() != null ? "figé le " + t.figeLe().format(DATE) : t.luLe() != null ? "lu le " + t.luLe().format(DATE) : "";
        return "Source : " + x.source() + (x.versionSource() != null ? " · " + x.versionSource() : "") + (quand.isEmpty() ? "" : " · " + quand);
    }

    // ================================================================ PDF

    public byte[] pdf(RedactionService.DocumentVue d, List<RedactionService.DocumentVue> paps) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A4, 50, 50, 50, 50);
        PdfWriter.getInstance(doc, out);
        doc.open();
        Font titre = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 20, ORANGE);
        Font sous = FontFactory.getFont(FontFactory.HELVETICA, 11, GRIS);
        doc.add(new Paragraph("République du Sénégal — SIGIF · GAR", sous));
        doc.add(Chunk.NEWLINE);
        doc.add(new Paragraph(d.titre(), titre));
        doc.add(new Paragraph(d.code() + " · " + statut(d) + " · gabarit " + d.gabarit(), sous));
        if (!paps.isEmpty()) {
            doc.add(Chunk.NEWLINE);
            doc.add(new Paragraph("Sommaire", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 13)));
            doc.add(new Paragraph("Présentation générale du ministère", sous));
            for (RedactionService.DocumentVue p : paps) doc.add(new Paragraph(p.titre(), sous));
        }
        sectionsPdf(doc, d);
        for (RedactionService.DocumentVue p : paps) {
            doc.newPage();
            doc.add(new Paragraph(p.titre(), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, ORANGE)));
            doc.add(new Paragraph(p.code() + " · " + statut(p), sous));
            sectionsPdf(doc, p);
        }
        doc.close();
        return out.toByteArray();
    }

    private void sectionsPdf(Document doc, RedactionService.DocumentVue d) {
        Font h = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 13);
        Font h2 = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11);
        Font corps = FontFactory.getFont(FontFactory.HELVETICA, 10);
        Font petit = FontFactory.getFont(FontFactory.HELVETICA_OBLIQUE, 8, GRIS);
        for (RedactionService.SectionVue s : d.sections()) {
            Paragraph t = new Paragraph(s.numero() + ". " + s.titre(), h);
            t.setSpacingBefore(14);
            t.setSpacingAfter(4);
            doc.add(t);
            for (Bloc b : blocs(s.contenu())) {
                Paragraph p = switch (b.type()) {
                    case "titre" -> new Paragraph(b.texte(), h2);
                    case "puce" -> new Paragraph("• " + b.texte(), corps);
                    default -> new Paragraph(b.texte(), corps);
                };
                p.setSpacingAfter(4);
                doc.add(p);
            }
            for (RedactionService.TableauVue tv : s.tableaux()) {
                CatalogueTableaux.Tableau x = tv.donnees();
                Paragraph c = new Paragraph(x.code() + " — " + x.titre(), h2);
                c.setSpacingBefore(6);
                doc.add(c);
                if (!x.disponible() || x.colonnes().isEmpty()) {
                    doc.add(new Paragraph(x.message() == null ? "Tableau non disponible" : x.message(), petit));
                    continue;
                }
                PdfPTable tab = new PdfPTable(x.colonnes().size());
                tab.setWidthPercentage(100);
                tab.setSpacingBefore(3);
                Font fe = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 7.5f, Color.WHITE);
                Font fc = FontFactory.getFont(FontFactory.HELVETICA, 7.5f);
                Font fg = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 7.5f);
                for (String col : x.colonnes()) {
                    PdfPCell cell = new PdfPCell(new Phrase(col, fe));
                    cell.setBackgroundColor(GRIS);
                    tab.addCell(cell);
                }
                for (CatalogueTableaux.Ligne l : x.lignes()) {
                    for (int i = 0; i < x.colonnes().size(); i++) {
                        String v = i < l.cellules().size() ? l.cellules().get(i) : "";
                        PdfPCell cell = new PdfPCell(new Phrase(v, l.niveau() < 2 ? fg : fc));
                        if (l.niveau() < 2) cell.setBackgroundColor(FOND);
                        if (i > 0 && v.matches("[-\\d\\u202f\\s,.%—]+")) cell.setHorizontalAlignment(com.lowagie.text.Element.ALIGN_RIGHT);
                        tab.addCell(cell);
                    }
                }
                doc.add(tab);
                doc.add(new Paragraph(source(tv), petit));
            }
        }
    }

    // ================================================================ Word

    public byte[] word(RedactionService.DocumentVue d, List<RedactionService.DocumentVue> paps) {
        try (XWPFDocument doc = new XWPFDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            texte(doc, "République du Sénégal — SIGIF · GAR", 10, false, "5D5F62");
            texte(doc, d.titre(), 20, true, "FF6011");
            texte(doc, d.code() + " · " + statut(d) + " · gabarit " + d.gabarit(), 10, false, "5D5F62");
            if (!paps.isEmpty()) {
                texte(doc, "Sommaire", 13, true, null);
                texte(doc, "Présentation générale du ministère", 10, false, null);
                for (RedactionService.DocumentVue p : paps) texte(doc, p.titre(), 10, false, null);
            }
            sectionsWord(doc, d);
            for (RedactionService.DocumentVue p : paps) {
                doc.createParagraph().setPageBreak(true);
                texte(doc, p.titre(), 16, true, "FF6011");
                texte(doc, p.code() + " · " + statut(p), 10, false, "5D5F62");
                sectionsWord(doc, p);
            }
            doc.write(out);
            return out.toByteArray();
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static XWPFRun texte(XWPFDocument doc, String t, int taille, boolean gras, String couleur) {
        XWPFRun r = doc.createParagraph().createRun();
        r.setText(t);
        r.setFontSize(taille);
        r.setBold(gras);
        if (couleur != null) r.setColor(couleur);
        return r;
    }

    private void sectionsWord(XWPFDocument doc, RedactionService.DocumentVue d) {
        for (RedactionService.SectionVue s : d.sections()) {
            texte(doc, s.numero() + ". " + s.titre(), 13, true, null);
            for (Bloc b : blocs(s.contenu()))
                texte(doc, ("puce".equals(b.type()) ? "• " : "") + b.texte(), "titre".equals(b.type()) ? 11 : 10, "titre".equals(b.type()), null);
            for (RedactionService.TableauVue tv : s.tableaux()) {
                CatalogueTableaux.Tableau x = tv.donnees();
                texte(doc, x.code() + " — " + x.titre(), 10, true, null);
                if (!x.disponible() || x.colonnes().isEmpty()) {
                    texte(doc, x.message() == null ? "Tableau non disponible" : x.message(), 8, false, "5D5F62").setItalic(true);
                    continue;
                }
                XWPFTable tab = doc.createTable(x.lignes().size() + 1, x.colonnes().size());
                tab.setWidth("100%");
                for (int i = 0; i < x.colonnes().size(); i++) cellule(tab.getRow(0).getCell(i), x.colonnes().get(i), true, "5D5F62", "FFFFFF");
                for (int r = 0; r < x.lignes().size(); r++) {
                    CatalogueTableaux.Ligne l = x.lignes().get(r);
                    for (int i = 0; i < x.colonnes().size(); i++)
                        cellule(tab.getRow(r + 1).getCell(i), i < l.cellules().size() ? l.cellules().get(i) : "", l.niveau() < 2,
                                l.niveau() < 2 ? "F2F2F2" : null, null);
                }
                texte(doc, source(tv), 8, false, "5D5F62").setItalic(true);
            }
        }
    }

    private static void cellule(XWPFTableCell c, String t, boolean gras, String fond, String couleur) {
        if (fond != null) c.setColor(fond);
        XWPFParagraph p = c.getParagraphs().get(0);
        XWPFRun r = p.createRun();
        r.setText(t);
        r.setFontSize(8);
        r.setBold(gras);
        if (couleur != null) r.setColor(couleur);
    }
}

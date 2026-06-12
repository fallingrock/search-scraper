import com.midrange.scraper.DateParser;

void main() throws IOException {

    Files.readAllLines(Path.of("./bad-dates.txt"))
         .forEach(original -> {
             var modified = DateParser.parseDate(original);

             System.out.println("Original string: " + original);
             System.out.println("Modified string: " + modified);
         });
}
